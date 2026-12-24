package com.example.search.command;

import com.example.search.service.InternSiteServiceTest;
import com.example.search.core.ScoreConfig;
import com.example.search.model.Period;
import com.example.search.model.Region;
import com.example.search.model.SearchRequest;
import com.example.search.model.SearchResponse;
import com.example.search.model.SearchResult;
import com.example.search.model.TreeResult;
import com.example.search.model.UserPreference;
import com.example.search.service.HTMLHandler;
import com.example.search.service.PageContent;
import com.example.search.service.TavilySearchService;
import com.example.search.service.TavilyUnavailableException;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.HashMap;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Tavily 用 Mockito mock，網頁用記憶體中的固定 HTML，不連網路。 */
class SearchCommandTest {

    /** 依網址回傳固定 HTML；沒有登記的網址丟出 403。 */
    static class FakeHandler extends HTMLHandler {
        final Map<String, String> pages = new HashMap<>();
        final Map<String, Integer> status = new HashMap<>();

        FakeHandler page(String url, String title, String body) {
            pages.put(url, "<html><head><title>" + title + "</title></head><body><p>" + body + " "
                    + "。".repeat(160) + "</p></body></html>");
            return this;
        }

        @Override
        public PageContent fetch(String url) throws IOException {
            String html = pages.get(url);
            if (html == null) throw new org.jsoup.HttpStatusException("x", status.getOrDefault(url, 403), url);
            return HTMLHandler.extract(url, Jsoup.parse(html, url));
        }
    }

    private static SearchResult r(String url, String title, String content, String raw) {
        return new SearchResult(title, url, content, raw, 0.5, 1);   // Tavily 名次從 1 開始
    }

    @Test
    void mergeInterleavesQueriesDedupesAndRenumbers() {
        List<SearchResult> q1 = List.of(r("https://a.com/", "A", "", ""), r("https://b.com", "B", "", ""));
        List<SearchResult> q2 = List.of(r("https://a.com?utm_source=x", "A2", "", ""), r("https://c.com", "C", "", ""));
        List<SearchResult> merged = SearchCommand.merge(List.of(q1, q2), 30);
        assertEquals(List.of("https://a.com/", "https://b.com", "https://c.com"),
                merged.stream().map(SearchResult::url).toList());
        assertEquals(List.of(1, 2, 3), merged.stream().map(SearchResult::tavilyRank).toList());
        assertEquals("A", merged.get(0).title());   // 以第一次出現為準

        assertEquals(2, SearchCommand.merge(List.of(q1, q2), 2).size());
    }

    @Test
    void mergePutsArticlePagesLast() {
        List<SearchResult> q1 = List.of(r("https://www.cake.me/resources/pm-guide", "PM 是什麼？", "", ""),
                r("https://medium.com/@a/pm", "我的 PM 實習心得", "", ""));
        List<SearchResult> q2 = List.of(r("https://www.yourator.co/companies/x/jobs/1", "PM 實習生", "", ""),
                r("https://www.cake.me/companies/y/jobs/pm-intern", "產品經理實習生", "", ""));
        List<SearchResult> merged = SearchCommand.merge(List.of(q1, q2), 30);
        assertEquals(List.of("https://www.yourator.co/companies/x/jobs/1", "https://www.cake.me/companies/y/jobs/pm-intern",
                        "https://www.cake.me/resources/pm-guide", "https://medium.com/@a/pm"),
                merged.stream().map(SearchResult::url).toList());
        assertEquals(List.of(1, 2, 3, 4), merged.stream().map(SearchResult::tavilyRank).toList());
        // 名額不夠時先捨棄文章頁
        assertEquals(List.of("https://www.yourator.co/companies/x/jobs/1", "https://www.cake.me/companies/y/jobs/pm-intern"),
                SearchCommand.merge(List.of(q1, q2), 2).stream().map(SearchResult::url).toList());
    }

    @Test
    void addsInternSitePostingsAfterTavilyCandidates() {
        TavilySearchService tavily = mock(TavilySearchService.class);
        when(tavily.search(anyString())).thenReturn(List.of(r("https://a.com/x", "設計公司", "", "")));
        String job = "https://youth.kcg.gov.tw/intern/InternshipJobOpportunity.aspx?n=230&sn=A1";
        FakeHandler h = new FakeHandler().page("https://a.com/x", "設計公司", "關於我們")
                .page(job, "大港青年實習站-高雄好職", "工作內容 協助海報設計 高雄市大寮區"
                        + "<a href='https://youth.kcg.gov.tw/intern/Other.aspx'>其他實習職缺</a>");
        for (String list : ScoreConfig.INTERN_SITE_LISTS) h.pages.put(list, InternSiteServiceTest.LIST);

        SearchResponse res = new SearchCommand(tavily, h, 10_000).execute(SearchRequest.of("設計"));
        TreeResult first = res.results().get(0);
        assertEquals(job, first.url());
        assertEquals("平面設計實習生（舊振南食品股份有限公司）", first.title());   // 不用網站名稱當標題
        assertEquals(0, first.tavilyRank());
        assertTrue(first.root().children().isEmpty());   // 不展開子連結（INTERN_SITE_MAX_DEPTH）
        assertEquals(1, res.results().get(1).tavilyRank());   // Tavily 的名次不受影響
        assertTrue(res.meta().failedQueries().isEmpty());
    }

    @Test
    void gonePagesAreMarkedExpired() {
        TavilySearchService tavily = mock(TavilySearchService.class);
        when(tavily.search(anyString())).thenReturn(List.of(
                r("https://a.com/gone", "行銷實習生", "行銷實習生 招募", ""),
                r("https://b.com/blocked", "行銷實習生二", "行銷實習生 招募", "")));
        FakeHandler h = new FakeHandler();
        h.status.put("https://a.com/gone", 404);

        for (TreeResult t : new SearchCommand(tavily, h, 10_000).execute(SearchRequest.of("行銷")).results()) {
            assertEquals(t.url().endsWith("gone") ? "網頁已下架" : null, t.expiredNote());   // 403 不算
        }
    }

    @Test
    void ranksByOurScoreNotTavilyOrder() {
        TavilySearchService tavily = mock(TavilySearchService.class);
        when(tavily.search(anyString())).thenReturn(List.of(
                // 標題不能像心得文，不然合併時就排到後面了（§5.3），測不到「依我們的分數排序」
                r("https://blog.example.com/post", "行銷課程", "", ""),
                r("https://careers.example.com/intern", "實習", "", "")));
        FakeHandler h = new FakeHandler()
                .page("https://blog.example.com/post", "實習心得", "課程 懶人包")
                .page("https://careers.example.com/intern", "暑期實習生招募", "不限科系 實習津貼");

        SearchResponse res = new SearchCommand(tavily, h, 10_000).execute(SearchRequest.of("行銷"));
        List<TreeResult> rs = res.results();
        assertEquals("https://careers.example.com/intern", rs.get(0).url());
        assertEquals(2, rs.get(0).tavilyRank());
        assertEquals(1, rs.get(0).rank());
        assertEquals("careers.example.com", rs.get(0).domain());
        assertEquals("zh", rs.get(0).lang());
        assertEquals(List.of("行銷 實習", "行銷 實習生 招募", "marketing internship Taiwan", "行銷 實習生（求職平台）"),
                res.meta().queries());
        assertTrue(res.relatedTerms().isEmpty());
    }

    @Test
    void blockedRootFallsBackToRawContentThenContent() {
        TavilySearchService tavily = mock(TavilySearchService.class);
        when(tavily.search(anyString())).thenReturn(List.of(
                r("https://www.104.com.tw/job/1", "行銷實習生", "摘要", "實習 不限科系 實習津貼"),
                r("https://www.104.com.tw/job/2", "行銷實習生", "實習", "")));
        SearchResponse res = new SearchCommand(tavily, new FakeHandler(), 10_000).execute(SearchRequest.of("行銷"));
        TreeResult first = res.results().get(0);
        assertEquals("https://www.104.com.tw/job/1", first.url());
        assertEquals("Tavily raw_content", first.root().fallback());
        assertTrue(first.root().error().startsWith("HTTP 403"));
        assertEquals("Tavily content", res.results().get(1).root().fallback());
        assertEquals(0, res.meta().pagesFetched());
    }

    @Test
    void queryRelevanceIsAFactorOnTreeScore() {
        TavilySearchService tavily = mock(TavilySearchService.class);
        when(tavily.search(anyString())).thenReturn(List.of(
                r("https://careers.listing.com/intern", "", "", ""),
                r("https://www.cake.me/jobs/marketing-intern", "", "", "")));
        FakeHandler h = new FakeHandler()
                .page("https://careers.listing.com/intern", "2027 暑期實習 實習生 internship 總表",
                        "不限科系 實習津貼 工作內容 應徵方式</p><p>職缺類別：行銷、財務、工程")
                .page("https://www.cake.me/jobs/marketing-intern", "行銷實習生", "工作內容");
        List<TreeResult> rs = new SearchCommand(tavily, h, 10_000).execute(SearchRequest.of("行銷")).results();
        TreeResult listing = rs.stream().filter(x -> x.url().contains("listing")).findFirst().orElseThrow();
        TreeResult cake = rs.stream().filter(x -> x.url().contains("cake")).findFirst().orElseThrow();
        assertEquals(1, listing.queryLevel());   // 「行銷、財務、工程」：有提到，但不和實習詞同一行
        assertEquals(3, cake.queryLevel());      // 標題「行銷實習生」
        // 排序分數 = treeScore × 係數；兩筆依排序分數一起排（§6.10）
        assertEquals(listing.treeScore() * ScoreConfig.queryFactor(1), listing.rankScore(), 1e-9);
        assertEquals(cake.treeScore(), cake.rankScore(), 1e-9);
        assertTrue(rs.get(0).rankScore() >= rs.get(1).rankScore());
    }

    @Test
    void preferenceMovesMatchingTreeUp() {
        TavilySearchService tavily = mock(TavilySearchService.class);
        when(tavily.search(anyString())).thenReturn(List.of(
                r("https://careers.a.com/intern", "", "", ""),
                r("https://careers.b.com/intern", "", "", "")));
        FakeHandler h = new FakeHandler()
                .page("https://careers.a.com/intern", "暑期實習 實習生", "不限科系 工作地點：高雄")
                .page("https://careers.b.com/intern", "實習生", "工作地點：台北市");
        SearchRequest req = new SearchRequest("行銷", new UserPreference(Region.TAIPEI, Period.ANY), false);
        SearchResponse res = new SearchCommand(tavily, h, 10_000).execute(req);
        assertEquals(5, res.meta().queries().size());   // 有偏好時多一個 Q4
        TreeResult top = res.results().get(0);
        assertEquals("https://careers.b.com/intern", top.url());
        assertEquals(1, top.prefLevel());
        assertEquals(List.of("台北 ✓"), top.prefTags());
        assertEquals(List.of("地區不符"), res.results().get(1).prefTags());
        assertTrue(res.results().get(1).treeScore() > top.treeScore());   // 分數較高但地區不符，排在後面
    }

    @Test
    void someQueriesFailingIsOk() {
        TavilySearchService tavily = mock(TavilySearchService.class);
        when(tavily.search(anyString())).thenThrow(new TavilyUnavailableException("x"));
        doReturn(List.of(r("https://a.com", "實習", "實習", ""))).when(tavily).search("行銷 實習");
        SearchResponse res = new SearchCommand(tavily, new FakeHandler(), 10_000).execute(SearchRequest.of("行銷"));
        assertEquals(1, res.results().size());
        assertEquals(List.of("行銷 實習生 招募", "marketing internship Taiwan", ScoreConfig.INTERN_SITE_NAME),
                res.meta().failedQueries());
        assertEquals("未提到「行銷」（網頁讀不到，依搜尋摘要）", res.results().get(0).queryTag());
    }

    @Test
    void allQueriesFailingThrows() {
        TavilySearchService tavily = mock(TavilySearchService.class);
        when(tavily.search(anyString())).thenThrow(new TavilyUnavailableException("x"));
        when(tavily.search(anyString(), anyList())).thenThrow(new TavilyUnavailableException("x"));
        SearchCommand cmd = new SearchCommand(tavily, new FakeHandler(), 10_000);
        assertThrows(TavilyUnavailableException.class, () -> cmd.execute(SearchRequest.of("行銷")));
    }

    @Test
    void noResultsGivesEmptyList() {
        TavilySearchService tavily = mock(TavilySearchService.class);
        when(tavily.search(anyString())).thenReturn(List.of());
        SearchResponse res = new SearchCommand(tavily, new FakeHandler(), 10_000).execute(SearchRequest.of("行銷"));
        assertTrue(res.results().isEmpty());
        assertEquals(0, res.meta().candidates());
    }

    // ---------------- Stage 4（§4.4） ----------------

    /** 三個網站都提到「社群經營」，讓它成為相關詞。 */
    private static FakeHandler threeMarketingSites() {
        return new FakeHandler()
                .page("https://a.com", "行銷實習生", "社群經營 品牌")
                .page("https://b.com", "行銷實習生", "社群經營 品牌")
                .page("https://c.com", "行銷實習生", "社群經營 品牌");
    }

    private static List<SearchResult> threeResults() {
        return List.of(r("https://a.com", "", "", ""), r("https://b.com", "", "", ""), r("https://c.com", "", "", ""));
    }

    @Test
    void returnsRelatedTermsFromTopResults() {
        TavilySearchService tavily = mock(TavilySearchService.class);
        when(tavily.search(anyString())).thenReturn(threeResults());
        SearchResponse res = new SearchCommand(tavily, threeMarketingSites(), 10_000).execute(SearchRequest.of("行銷"));
        assertTrue(res.relatedTerms().contains("社群經營"), res.relatedTerms().toString());
        assertTrue(res.meta().expandQueries().isEmpty());
        assertTrue(res.results().stream().allMatch(t -> t.round() == 0));
    }

    @Test
    void expandRunsOneMoreRoundAndMerges() {
        TavilySearchService tavily = mock(TavilySearchService.class);
        when(tavily.search(anyString())).thenReturn(threeResults());
        // 延伸查詢：一筆新的（標題含行銷）、一筆和 round 0 重複
        doReturn(List.of(r("https://new.com", "", "", ""), r("https://a.com", "", "", "")))
                .when(tavily).search("行銷 社群經營 實習");
        FakeHandler h = threeMarketingSites().page("https://new.com", "行銷實習生 社群經營", "社群經營 品牌 不限科系");

        SearchRequest req = new SearchRequest("行銷", null, true);
        SearchResponse res = new SearchCommand(tavily, h, 10_000).execute(req);
        assertEquals(2, res.meta().expandQueries().size());
        assertTrue(res.meta().expandQueries().contains("行銷 社群經營 實習"), res.meta().expandQueries().toString());
        assertEquals(4, res.results().size());   // a.com 不會重複
        TreeResult fresh = res.results().stream().filter(t -> t.url().equals("https://new.com")).findFirst().orElseThrow();
        assertEquals(1, fresh.round());
        assertEquals("社群經營", fresh.roundTerm());
        assertEquals(1, fresh.rank());   // 和 round 0 一起重新排序；分數最高
    }

    @Test
    void expandQueryAvoidsRepeatingTheQuery() {
        assertEquals("數位行銷 實習", SearchCommand.expandQuery("行銷", "數位行銷"));
        assertEquals("行銷 社群經營 實習", SearchCommand.expandQuery("行銷", "社群經營"));
    }

    @Test
    void relatedCommandSearchesQueryPlusTermButRanksByOriginalQuery() {
        TavilySearchService tavily = mock(TavilySearchService.class);
        when(tavily.search(anyString())).thenReturn(threeResults());
        SearchRequest req = new SearchRequest("行銷", null, false, "社群經營");
        SearchResponse res = new RelatedCommand(tavily, threeMarketingSites(), 10_000).execute(req);
        assertEquals(List.of("行銷 社群經營 實習", "行銷 社群經營 實習生 招募", "行銷 社群經營 實習生（求職平台）"),
                res.meta().queries());
        assertEquals("有「行銷」實習", res.results().get(0).queryTag());
        assertFalse(res.relatedTerms().contains("社群經營"));   // 已經點選的詞不再列出

        SearchCommand cmd = new RelatedCommand(tavily, threeMarketingSites(), 10_000);
        assertThrows(IllegalArgumentException.class, () -> cmd.execute(SearchRequest.of("行銷")));
    }

    @Test
    void repostsAreFoldedAndOldAnnouncementsMarked() {
        TavilySearchService tavily = mock(TavilySearchService.class);
        when(tavily.search(anyString())).thenReturn(List.of(
                r("https://www.nycu.edu.tw/news/1", "", "", ""),
                r("https://osa.nycu.edu.tw/news/1", "", "", ""),
                r("https://old.edu.tw/2025", "", "", "")));
        String body = "輝達 NVIDIA 台灣學生實習開放申請，歡迎電機、資工相關科系同學投遞，行銷實習生";
        FakeHandler h = new FakeHandler()
                .page("https://www.nycu.edu.tw/news/1", "NVIDIA 2027 行銷實習生招募 | 陽明交大", body)
                .page("https://osa.nycu.edu.tw/news/1", "NVIDIA 2027 行銷實習生招募 | 學務處", body)
                .page("https://old.edu.tw/2025", "2025 年暑期行銷實習生", "行銷實習生");
        Clock dec2026 = Clock.fixed(Instant.parse("2026-12-17T00:00:00Z"), ZoneOffset.UTC);
        List<TreeResult> rs = new SearchCommand(tavily, h, 10_000, dec2026).execute(SearchRequest.of("行銷")).results();
        assertEquals(2, rs.size());
        TreeResult kept = rs.stream().filter(x -> x.url().contains("nycu")).findFirst().orElseThrow();
        assertEquals(1, kept.reposts().size());
        assertEquals(0, kept.expiredYear());
        TreeResult old = rs.stream().filter(x -> x.url().contains("old")).findFirst().orElseThrow();
        assertEquals(2025, old.expiredYear());
        assertEquals(old.treeScore() * ScoreConfig.EXPIRED_FACTOR, old.rankScore(), 1e-9);
        assertEquals(List.of(1, 2), rs.stream().map(TreeResult::rank).toList());   // 合併後重新編號
    }

    @Test
    void q5SearchesOnlyJobPlatforms() {
        TavilySearchService tavily = mock(TavilySearchService.class);
        when(tavily.search(anyString())).thenReturn(List.of());
        when(tavily.search(anyString(), anyList())).thenReturn(List.of(r("https://www.yourator.co/jobs/1", "", "", "")));
        FakeHandler h = new FakeHandler().page("https://www.yourator.co/jobs/1", "行銷實習生", "行銷實習生 不限科系");
        SearchResponse res = new SearchCommand(tavily, h, 10_000).execute(SearchRequest.of("行銷"));
        verify(tavily).search("行銷 實習生", ScoreConfig.PLATFORM_QUERY_HOSTS);
        assertEquals("https://www.yourator.co/jobs/1", res.results().get(0).url());
    }

    @Test
    void nonTaiwanPageIsMovedDown() {
        TavilySearchService tavily = mock(TavilySearchService.class);
        when(tavily.search(anyString())).thenReturn(List.of(
                r("https://www.shixiseng.com/intern/1", "", "", ""),
                r("https://careers.b.com/intern", "", "", "")));
        FakeHandler h = new FakeHandler()
                .page("https://www.shixiseng.com/intern/1", "行銷实习生招聘", "行銷实习生 不限科系 實習津貼 暑期實習")
                .page("https://careers.b.com/intern", "行銷實習生", "行銷實習生");
        List<TreeResult> rs = new SearchCommand(tavily, h, 10_000).execute(SearchRequest.of("行銷")).results();
        TreeResult foreign = rs.stream().filter(x -> x.url().contains("shixiseng")).findFirst().orElseThrow();
        assertTrue(foreign.nonTaiwan());
        assertEquals(ScoreConfig.queryFactor(foreign.queryLevel()) * ScoreConfig.NON_TAIWAN_FACTOR, foreign.rankFactor(), 1e-9);
        assertEquals("https://careers.b.com/intern", rs.get(0).url());
        assertFalse(rs.stream().filter(x -> x.url().contains("careers.b")).findFirst().orElseThrow().nonTaiwan());
    }
}
