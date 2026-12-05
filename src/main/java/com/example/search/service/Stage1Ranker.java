package com.example.search.service;

import com.example.search.core.Keyword;
import com.example.search.core.KeywordCount;
import com.example.search.model.KeywordStat;
import com.example.search.core.Node;
import com.example.search.model.PageRankResult;
import com.example.search.core.ScoreConfig;
import com.example.search.core.UrlNormalizer;
import com.example.search.model.Stage1Report;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Stage 1：Page Ranking。只讀 root，不展開子連結（§4.1）。 */
public class Stage1Ranker {

    private final HTMLHandler handler;

    public Stage1Ranker() {
        this(new HTMLHandler());
    }

    public Stage1Ranker(HTMLHandler handler) {
        this.handler = handler;
    }

    public Stage1Report run(Path urlFile) throws IOException {
        long start = System.currentTimeMillis();
        List<PageRankResult> results = rank(readUrlFile(urlFile));
        return new Stage1Report(OffsetDateTime.now().toString(), urlFile.toString(),
                System.currentTimeMillis() - start, results);
    }

    /** 平行讀取每個網址，計算 nodeScore + 網域加分，由高到低排序。 */
    public List<PageRankResult> rank(List<String> urls) {
        List<Node> nodes = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, Math.min(ScoreConfig.THREAD_POOL, urls.size())));
        try {
            List<Future<Node>> futures = new ArrayList<>();
            for (String url : urls) {
                futures.add(pool.submit(() -> buildNode(url)));
            }
            for (Future<Node> f : futures) {
                try {
                    nodes.add(f.get());
                } catch (ExecutionException e) {
                    throw new IllegalStateException(e.getCause());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        } finally {
            pool.shutdownNow();
        }

        // 讀取失敗的頁面排在最後；其餘依分數由高到低（穩定排序，同分保留檔案順序）
        nodes.sort(Comparator.comparing((Node n) -> !n.isFetched())
                .thenComparing(Comparator.comparingDouble(Stage1Ranker::score).reversed()));

        List<PageRankResult> results = new ArrayList<>();
        int rank = 1;
        for (Node n : nodes) {
            results.add(toResult(rank++, n));
        }
        return results;
    }

    Node buildNode(String url) {
        Node node = new Node(url, 0);
        try {
            PageContent page = handler.fetch(url);
            node.setContent(page.title(), page.headText(), page.bodyText());
        } catch (IOException | RuntimeException e) {
            node.markFailed(describe(e));
        }
        node.calculateNodeScore();
        return node;
    }

    static double score(Node n) {
        return n.getNodeScore() + n.getDomainBonus();
    }

    static PageRankResult toResult(int rank, Node n) {
        List<KeywordStat> stats = new ArrayList<>();
        for (Map.Entry<Keyword, KeywordCount> e : n.getKeywordCounts().entrySet()) {
            Keyword k = e.getKey();
            KeywordCount c = e.getValue();
            stats.add(new KeywordStat(k.term(), k.group(), k.weight(),
                    c.getTitle(), c.getHead(), c.getBody(), c.score(k.weight())));
        }
        return new PageRankResult(rank, n.getUrl(), n.getTitle(), score(n), n.getNodeScore(),
                n.getDomainBonus(), n.getExpCount(), n.isFetched(), n.getError(), stats);
    }

    private static String describe(Exception e) {
        if (e instanceof UnusablePageException) return e.getMessage();
        if (e instanceof org.jsoup.HttpStatusException h) {
            return "HTTP " + h.getStatusCode() + (h.getStatusCode() == 403 ? "（網站拒絕程式讀取）" : "");
        }
        if (e instanceof java.net.SocketTimeoutException) return "逾時";
        if (e instanceof org.jsoup.UnsupportedMimeTypeException m) return "非 HTML（" + m.getMimeType() + "）";
        return e.getClass().getSimpleName() + (e.getMessage() == null ? "" : "：" + e.getMessage());
    }

    /** 每行一個網址；略過空行與 # 開頭的註解；依正規化網址去重，保留第一次出現的順序。 */
    public static List<String> readUrlFile(Path file) throws IOException {
        Map<String, String> unique = new LinkedHashMap<>();
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String s = line.strip();
            if (s.isEmpty() || s.startsWith("#")) continue;
            unique.putIfAbsent(UrlNormalizer.normalize(s), s);
        }
        return new ArrayList<>(unique.values());
    }
}
