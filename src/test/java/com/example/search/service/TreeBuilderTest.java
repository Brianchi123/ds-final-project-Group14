package com.example.search.service;

import com.example.search.core.Node;
import com.example.search.core.Tree;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 用假的 HTMLHandler（記憶體中的固定頁面）測試建樹，不連網路。 */
class TreeBuilderTest {

    /** 依網址回傳固定 HTML；沒有登記的網址丟出 404。 */
    static class FakeHandler extends HTMLHandler {
        final Map<String, String> pages = new HashMap<>();
        final Map<String, Long> delays = new HashMap<>();

        FakeHandler page(String url, String title, String body, String... links) {
            StringBuilder html = new StringBuilder("<html><head><title>").append(title).append("</title></head><body><p>")
                    .append(body).append(" ").append("填充文字".repeat(40)).append("</p>");
            for (String l : links) html.append("<a href=\"").append(l).append("\">link</a>");
            pages.put(url, html.append("</body></html>").toString());
            return this;
        }

        @Override
        public PageContent fetch(String url) throws IOException {
            Long d = delays.get(url);
            if (d != null) {
                try {
                    Thread.sleep(d);
                } catch (InterruptedException e) {
                    throw new IOException("interrupted");
                }
            }
            String html = pages.get(url);
            if (html == null) throw new org.jsoup.HttpStatusException("not found", 404, url);
            return HTMLHandler.extract(url, Jsoup.parse(html, url));
        }
    }

    private static Node child(Node n, String url) {
        return n.getChildren().stream().filter(c -> c.getUrl().equals(url)).findFirst()
                .orElseThrow(() -> new AssertionError("找不到子節點 " + url + "，現有：" +
                        n.getChildren().stream().map(Node::getUrl).toList()));
    }

    @Test
    void buildsTwoLevelsAndStopsAtMaxDepth() {
        FakeHandler h = new FakeHandler()
                .page("https://a.com", "暑期實習", "", "/jobs", "/about")
                .page("https://a.com/jobs", "實習職缺", "", "/jobs/1")
                .page("https://a.com/about", "關於", "")
                .page("https://a.com/jobs/1", "實習", "", "/jobs/1/deeper")
                .page("https://a.com/jobs/1/deeper", "實習", "");
        Tree t = new TreeBuilder(h).build(List.of("https://a.com"), 10_000).trees().get(0);

        Node root = t.getRoot();
        assertEquals(2, root.getChildren().size());
        Node jobs = child(root, "https://a.com/jobs");
        Node d2 = child(jobs, "https://a.com/jobs/1");
        assertEquals(2, d2.getDepth());
        assertTrue(d2.getChildren().isEmpty(), "depth 2 不再展開");
        assertEquals(4, t.toList().size());
    }

    @Test
    void visitedPreventsCyclesAndDuplicates() {
        FakeHandler h = new FakeHandler()
                .page("https://a.com", "實習", "", "/x", "/y")
                .page("https://a.com/x", "實習", "", "/", "/y", "/z")     // 連回 root、連到兄弟 y
                .page("https://a.com/y", "實習", "", "/x")
                .page("https://a.com/z", "實習", "");
        Tree t = new TreeBuilder(h).build(List.of("https://a.com"), 10_000).trees().get(0);

        List<String> urls = t.toList().stream().map(Node::getUrl).toList();
        assertEquals(List.of("https://a.com", "https://a.com/x", "https://a.com/z", "https://a.com/y"), urls);
    }

    @Test
    void failedChildIsShownButNotAveraged() {
        FakeHandler h = new FakeHandler()
                .page("https://a.com", "首頁", "", "/ok", "/missing")
                .page("https://a.com/ok", "首頁", "時薪 時薪 時薪 時薪 時薪 時薪");   // 12 分
        TreeBuilder.Result r = new TreeBuilder(h).build(List.of("https://a.com"), 10_000);
        Tree t = r.trees().get(0);

        Node missing = child(t.getRoot(), "https://a.com/missing");
        assertFalse(missing.isFetched());
        assertEquals("HTTP 404", missing.getError());
        assertEquals(6.0, t.getScore(), 1e-9, "root 0 分 + 0.5 × 12（失敗的子頁面不算）");
        assertEquals(2, r.pagesFetched());
        assertEquals(1, r.pagesFailed());
        assertFalse(r.partial());
    }

    @Test
    void eachTreeHasItsOwnVisited() {
        FakeHandler h = new FakeHandler()
                .page("https://a.com", "實習", "", "https://shared.com/page")
                .page("https://b.com", "實習", "", "https://shared.com/page")
                .page("https://shared.com/page", "實習", "");
        List<Tree> trees = new TreeBuilder(h).build(List.of("https://a.com", "https://b.com"), 10_000).trees();
        assertEquals(1, trees.get(0).getRoot().getChildren().size());
        assertEquals(1, trees.get(1).getRoot().getChildren().size(), "不同的樹可以有相同的子頁面");
    }

    @Test
    void deadlineMarksUnfinishedPagesAndKeepsTheRest() {
        FakeHandler h = new FakeHandler()
                .page("https://a.com", "實習", "", "/slow", "/fast")
                .page("https://a.com/slow", "實習", "")
                .page("https://a.com/fast", "實習", "");
        h.delays.put("https://a.com/slow", 5_000L);
        TreeBuilder.Result r = new TreeBuilder(h).build(List.of("https://a.com"), 1_000);

        Node root = r.trees().get(0).getRoot();
        assertTrue(r.partial());
        assertFalse(child(root, "https://a.com/slow").isFetched());
        assertEquals(TreeBuilder.DEADLINE_REASON, child(root, "https://a.com/slow").getError());
        assertTrue(child(root, "https://a.com/fast").isFetched());
    }

    @Test
    void failedRootHasNoChildren() {
        Tree t = new TreeBuilder(new FakeHandler()).build(List.of("https://gone.com"), 10_000).trees().get(0);
        assertFalse(t.getRoot().isFetched());
        assertTrue(t.getRoot().getChildren().isEmpty());
        assertEquals(0.0, t.getScore());
    }

    /** 回 403 的假頁面。 */
    static class RefusingHandler extends FakeHandler {
        @Override
        public PageContent fetch(String url) throws IOException {
            if (url.contains("/blocked/")) throw new org.jsoup.HttpStatusException("forbidden", 403, url);
            return super.fetch(url);
        }
    }

    @Test
    void skipsPathsTheSiteRefusedAtTheNextLevel() {
        FakeHandler h = new RefusingHandler();
        h.page("https://a.com", "實習", "", "/blocked/1", "/ok")
                .page("https://a.com/ok", "實習", "", "/blocked/2", "/blocked/3", "/fine");
        h.page("https://a.com/fine", "實習", "");
        Tree t = new TreeBuilder(h).build(List.of("https://a.com"), 10_000).trees().get(0);

        Node ok = child(t.getRoot(), "https://a.com/ok");
        assertEquals("HTTP 403（網站拒絕程式讀取）", child(t.getRoot(), "https://a.com/blocked/1").getError());
        assertEquals(List.of("https://a.com/fine"), ok.getChildren().stream().map(Node::getUrl).toList(),
                "depth 1 被拒絕的路徑 /blocked/，depth 2 不再選");
    }

    @Test
    void blockKeyIsHostPlusParentPath() {
        assertEquals("www.cake.me/jobs/", TreeBuilder.blockKey("https://www.cake.me/jobs/for-it"));
        assertEquals("www.cake.me/companies/x/jobs/", TreeBuilder.blockKey("https://www.cake.me/companies/x/jobs/y?a=1"));
        assertEquals("a.com/", TreeBuilder.blockKey("https://a.com"));
    }

    @Test
    void rootIsRetriedOnceOnTimeoutOnly() {
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        FakeHandler h = new FakeHandler() {
            @Override
            public PageContent fetch(String url) throws IOException {
                if (calls.incrementAndGet() == 1) throw new java.net.SocketTimeoutException("slow");
                return super.fetch(url);
            }
        };
        h.page("https://a.com", "實習", "");
        Tree t = new TreeBuilder(h).build(List.of("https://a.com"), 10_000).trees().get(0);
        assertTrue(t.getRoot().isFetched());
        assertEquals(2, calls.get());
    }

    @Test
    void notRetriedOnRefusal() {
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        FakeHandler h = new FakeHandler() {
            @Override
            public PageContent fetch(String url) throws IOException {
                calls.incrementAndGet();
                throw new org.jsoup.HttpStatusException("forbidden", 403, url);
            }
        };
        new TreeBuilder(h).build(List.of("https://a.com"), 10_000);
        assertEquals(1, calls.get());
    }

    // ---------------- Stage 3：root 讀不到時改用 Tavily 內容（§5.2） ----------------

    @Test
    void failedRootUsesFallbackContent() {
        FakeHandler h = new FakeHandler();   // 沒有登記任何頁面 → 404
        TreeBuilder.Seed seed = new TreeBuilder.Seed("https://careers.example.com/intern", "暑期實習",
                "不限科系 實習津貼", "Tavily raw_content");
        TreeBuilder.Result r = new TreeBuilder(h).buildSeeds(List.of(seed), 10_000);
        Node root = r.trees().get(0).getRoot();
        assertTrue(root.isFetched());
        assertEquals("Tavily raw_content", root.getFallback());
        assertEquals("HTTP 404", root.getError());
        assertTrue(root.getChildren().isEmpty());   // 沒有 HTML，不展開子連結
        // 9（暑期實習 title）+ 3（不限科系）+ 2（實習津貼）+ 20（網域加分）
        assertEquals(34, r.trees().get(0).getScore(), 1e-9);
        assertEquals(0, r.pagesFetched());   // 改用 Tavily 內容不算「讀到」
        assertEquals(1, r.pagesFailed());
    }

    @Test
    void fallbackIsOnlyForRoot() {
        FakeHandler h = new FakeHandler().page("https://a.com", "實習", "", "/gone");
        TreeBuilder.Seed seed = new TreeBuilder.Seed("https://a.com", "t", "實習", "Tavily content");
        Node root = new TreeBuilder(h).buildSeeds(List.of(seed), 10_000).trees().get(0).getRoot();
        assertNull(root.getFallback());
        Node gone = child(root, "https://a.com/gone");
        assertFalse(gone.isFetched());
        assertNull(gone.getFallback());
    }

    @Test
    void seedWithoutFallbackStillFails() {
        Node root = new TreeBuilder(new FakeHandler()).buildSeeds(List.of(TreeBuilder.Seed.of("https://gone.com")), 10_000)
                .trees().get(0).getRoot();
        assertFalse(root.isFetched());
    }
}
