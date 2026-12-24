package com.example.search.service;

import com.example.search.core.Node;
import com.example.search.core.ScoreConfig;
import com.example.search.core.Tree;
import com.example.search.core.UrlNormalizer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * §7 建樹：把每個起始網址展開成一棵 Tree（最多到 depth 2、每頁 5 個子連結），並計算 treeScore。
 *
 * <p>一層一層建（所有 root → 所有 depth 1 → 所有 depth 2）：
 * <ul>
 *   <li>同一層的頁面用 ExecutorService 平行讀取。</li>
 *   <li>選子連結、寫入 visited 都在呼叫端的執行緒依樹的順序進行，所以結果穩定，不受讀取快慢影響；
 *       工作執行緒也不會互相等待，不會卡死。</li>
 *   <li>送出順序在各棵樹之間輪流，避免同一網站的請求擠在一起；
 *       同一網站的連線數與間隔由 HTMLHandler 的節流控制（{@link ScoreConfig#MAX_CONCURRENT_PER_HOST}）。</li>
 *   <li>某一層有頁面被網站拒絕（403、429、防爬蟲驗證頁）時，記下它的上層路徑（例如 cake.me/jobs/），
 *       下一層選子連結時跳過同一路徑，名額由其他連結遞補；不重試、也不嘗試繞過。</li>
 *   <li>超過時限時，取消還沒讀完的頁面，標成讀取失敗，用已經讀到的頁面計分（partial = true）。</li>
 * </ul>
 */
public class TreeBuilder {

    /** 建樹結果。 */
    public record Result(List<Tree> trees, boolean partial, int pagesFetched, int pagesFailed) {
    }

    /**
     * 一個起始網址，以及 root 讀取失敗時的備用內容（§5.2：Stage 3 起改用 Tavily 的 raw_content 或 content）。
     *
     * @param fallbackTitle  備用標題（Tavily 的 title）
     * @param fallbackText   備用內文；null 或空白時表示沒有備用內容（Stage 1、2）
     * @param fallbackSource 備用內容的來源，例如 "Tavily raw_content"
     * @param keepTitle      讀取成功時也用 fallbackTitle 當標題（§5.4 實習站的每個職缺頁 &lt;title&gt; 都是網站名稱）
     * @param maxDepth       這棵樹最多展開到第幾層（一般是 {@link ScoreConfig#MAX_DEPTH}）
     */
    public record Seed(String url, String fallbackTitle, String fallbackText, String fallbackSource, boolean keepTitle,
                       int maxDepth) {
        public Seed(String url, String fallbackTitle, String fallbackText, String fallbackSource) {
            this(url, fallbackTitle, fallbackText, fallbackSource, false, ScoreConfig.MAX_DEPTH);
        }

        public static Seed of(String url) {
            return new Seed(url, null, null, null);
        }

        boolean hasFallback() {
            return fallbackText != null && !fallbackText.isBlank();
        }
    }

    private record Job(int treeIndex, Tree tree, Node node, Seed seed, int maxDepth) {
    }

    /** 超過時限、沒讀完的頁面的失敗原因。 */
    public static final String DEADLINE_REASON = "超過時限，未讀取";

    private final HTMLHandler handler;

    public TreeBuilder(HTMLHandler handler) {
        this.handler = handler;
    }

    /** Stage 1、2：沒有備用內容，root 讀取失敗就是失敗。 */
    public Result build(List<String> rootUrls, long deadlineMs) {
        return buildSeeds(rootUrls.stream().map(Seed::of).toList(), deadlineMs);
    }

    /** Stage 3：root 讀取失敗時改用 Seed 的備用內容計分（§5.2、§6.5）；子頁面失敗一樣略過。 */
    public Result buildSeeds(List<Seed> seeds, long deadlineMs) {
        long deadline = System.currentTimeMillis() + deadlineMs;
        List<Tree> trees = new ArrayList<>();
        List<Job> level = new ArrayList<>();
        for (int i = 0; i < seeds.size(); i++) {
            Tree t = new Tree(seeds.get(i).url());
            trees.add(t);
            level.add(new Job(i, t, t.getRoot(), seeds.get(i), seeds.get(i).maxDepth()));
        }

        java.util.Set<String> blocked = new java.util.HashSet<>();
        boolean partial = false;
        int fetched = 0;
        int failed = 0;
        ExecutorService pool = Executors.newFixedThreadPool(ScoreConfig.THREAD_POOL);
        try {
            for (int depth = 0; depth <= ScoreConfig.MAX_DEPTH && !level.isEmpty(); depth++) {
                Map<Node, PageContent> pages = fetchLevel(pool, level, deadline);
                for (Job j : level) {
                    if (j.node().isFetched() && j.node().getFallback() == null) fetched++;
                    else failed++;
                    if (DEADLINE_REASON.equals(j.node().getError())) partial = true;
                    if (isRefusal(j.node().getError())) blocked.add(blockKey(j.node().getUrl()));
                }
                if (depth == ScoreConfig.MAX_DEPTH) break;
                level = expand(level, pages, depth + 1, blocked);
            }
        } finally {
            pool.shutdownNow();
        }

        for (Tree t : trees) t.calculateScore();
        return new Result(trees, partial, fetched, failed);
    }

    /** 平行讀取這一層的所有頁面；回傳讀取成功的頁面內容（給下一層選子連結用）。 */
    private Map<Node, PageContent> fetchLevel(ExecutorService pool, List<Job> level, long deadline) {
        Map<Node, Future<PageContent>> futures = new HashMap<>();
        for (Job j : interleave(level)) {
            futures.put(j.node(), pool.submit(() -> fetch(j.node())));
        }

        Map<Node, PageContent> pages = new HashMap<>();
        for (Job j : level) {   // 依樹的順序收結果
            Node node = j.node();
            Future<PageContent> f = futures.get(node);
            try {
                long remaining = Math.max(0, deadline - System.currentTimeMillis());
                PageContent page = f.get(remaining, TimeUnit.MILLISECONDS);
                boolean keep = node.getDepth() == 0 && j.seed() != null && j.seed().keepTitle();
                node.setContent(keep ? j.seed().fallbackTitle() : page.title(), page.headText(), page.bodyText());
                pages.put(node, page);
                if (node.getDepth() == 0) j.tree().visit(page.finalUrl());   // 轉址後的網址也算 visited
            } catch (TimeoutException | CancellationException e) {
                f.cancel(true);
                fail(j, DEADLINE_REASON);
            } catch (ExecutionException e) {
                Throwable cause = e.getCause();
                fail(j, cause instanceof Exception ex ? HTMLHandler.describe(ex) : String.valueOf(cause));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                f.cancel(true);
                fail(j, "中斷");
            }
        }
        return pages;
    }

    /** 讀取失敗：root 有備用內容時改用它（沒有 Document，所以不會展開子連結），否則標成失敗。 */
    private static void fail(Job j, String reason) {
        Seed seed = j.seed();
        if (j.node().getDepth() == 0 && seed != null && seed.hasFallback()) {
            j.node().setFallbackContent(seed.fallbackTitle(), seed.fallbackText(), reason, seed.fallbackSource());
        } else {
            j.node().markFailed(reason);
        }
    }

    /** 依樹的順序，為每個讀到內容的節點選子連結（§7.1），並建立下一層的節點。 */
    private static List<Job> expand(List<Job> level, Map<Node, PageContent> pages, int childDepth,
                                    java.util.Set<String> blocked) {
        List<Job> next = new ArrayList<>();
        for (Job j : level) {
            PageContent page = pages.get(j.node());
            if (page == null || childDepth > j.maxDepth()) continue;
            for (String link : HTMLHandler.getSubLinks(page, j.tree().getVisited(), ScoreConfig.MAX_CHILDREN,
                    url -> blocked.contains(blockKey(url)))) {
                if (!j.tree().visit(link)) continue;
                Node child = new Node(link, childDepth);
                j.node().addChild(child);
                next.add(new Job(j.treeIndex(), j.tree(), child, null, j.maxDepth()));
            }
        }
        return next;
    }

    /** 讀一頁；root 逾時時重試（{@link ScoreConfig#ROOT_RETRY_ON_TIMEOUT}），其他失敗不重試。 */
    private PageContent fetch(Node node) throws java.io.IOException {
        int retries = node.getDepth() == 0 ? ScoreConfig.ROOT_RETRY_ON_TIMEOUT : 0;
        while (true) {
            try {
                return handler.fetch(node.getUrl());
            } catch (java.net.SocketTimeoutException e) {
                if (retries-- <= 0 || Thread.currentThread().isInterrupted()) throw e;
            }
        }
    }

    /** 網站拒絕程式讀取的失敗原因（HTMLHandler.describe 的輸出）。 */
    static boolean isRefusal(String error) {
        return error != null && (error.startsWith("HTTP 403") || error.startsWith("HTTP 429")
                || error.equals("被防爬蟲驗證頁擋下"));   // 含「HTTP 429 後暫停讀取此網站」
    }

    /** host + 上層路徑，見 {@link HTMLHandler#parentPath(String)}。 */
    static String blockKey(String url) {
        return HTMLHandler.parentPath(url);
    }

    /** 送出順序：各棵樹輪流（第 1 棵的第 1 個、第 2 棵的第 1 個……），分散同一網站的請求。 */
    static List<Job> interleave(List<Job> level) {
        Map<Integer, List<Job>> byTree = new java.util.TreeMap<>();
        for (Job j : level) byTree.computeIfAbsent(j.treeIndex(), k -> new ArrayList<>()).add(j);
        List<Job> out = new ArrayList<>(level.size());
        for (int round = 0; out.size() < level.size(); round++) {
            for (List<Job> jobs : byTree.values()) {
                if (round < jobs.size()) out.add(jobs.get(round));
            }
        }
        return out;
    }
}
