package com.example.search.service;

import com.example.search.core.ScoreConfig;
import com.example.search.model.SearchResult;
import org.jsoup.HttpStatusException;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/** 列表的 HTML 結構取自大港青年實習站（2026-12-24）。 */
public class InternSiteServiceTest {

    private static String row(String sn, String job, String company) {
        return "<tr><td data-title='收藏'></td><td data-title='職缺名稱'><a href='InternshipJobOpportunity.aspx?n=230&sn=" + sn
                + "' title='" + job + "'><span>" + job + "<br/><i>" + company + "</i></span></a></td>"
                + "<td data-title='工作區域'>高雄市大寮區</td><td data-title='學歷要求'>大學</td>"
                + "<td data-title='工作待遇'>200元/時</td><td>我要應徵</td></tr>";
    }

    private static String page(String rows) {
        return "<html><head><title>大港青年實習站-高雄好職</title></head><body><table><tr><th>職缺名稱</th></tr>"
                + rows + "</table></body></html>";
    }

    public static final String LIST = page(row("A1", "平面設計實習生", "舊振南食品股份有限公司")
            + row("A2", "電商美編專員", "舊振南食品股份有限公司") + row("A3", "平面設計／視覺設計人員", "順發電腦"));

    /** 第 i 個列表回傳 html；沒給的回 404。 */
    private static InternSiteService service(String... lists) {
        return new InternSiteService(new HTMLHandler() {
            @Override
            public PageContent fetch(String url) throws IOException {
                int i = ScoreConfig.INTERN_SITE_LISTS.indexOf(url);
                if (i < 0 || i >= lists.length || lists[i] == null) throw new HttpStatusException("x", 404, url);
                return HTMLHandler.extract(url, Jsoup.parse(lists[i], url));
            }
        });
    }

    @Test
    void picksInternPostingsMatchingTheQuery() {
        List<SearchResult> rs = service(LIST).start(new QueryRelevance("設計")).await(5_000).postings();
        assertEquals(1, rs.size());   // 美編專員、設計人員沒有「實習」
        SearchResult r = rs.get(0);
        assertEquals("平面設計實習生（舊振南食品股份有限公司）", r.title());
        assertEquals("https://youth.kcg.gov.tw/intern/InternshipJobOpportunity.aspx?n=230&sn=A1", r.url());
        assertEquals("高雄市大寮區・200元/時", r.content());
        assertEquals(0, r.tavilyRank());
        assertTrue(service(LIST).start(new QueryRelevance("行銷")).await(5_000).postings().isEmpty());
        assertTrue(service(LIST).start(new QueryRelevance("台積電 設計")).await(5_000).postings().isEmpty());   // 每個詞都要對得上
    }

    @Test
    void dedupesAcrossListsAndLimits() {
        String many = page(IntStream.range(0, 9).mapToObj(i -> row("B" + i, "設計實習生" + i, "公司")).collect(Collectors.joining()));
        assertEquals(1, service(LIST, LIST).start(new QueryRelevance("設計")).await(5_000).postings().size());
        assertEquals(ScoreConfig.INTERN_SITE_MAX_POSTINGS, service(many).start(new QueryRelevance("設計")).await(5_000).postings().size());
    }

    @Test
    void skipsUnreadableListsAndReportsIncomplete() {
        InternSiteService.Result partial = service(null, LIST).start(new QueryRelevance("設計")).await(5_000);
        assertEquals(1, partial.postings().size());
        assertFalse(partial.complete());
        assertTrue(service(LIST, LIST, LIST, LIST).start(new QueryRelevance("設計")).await(5_000).complete());
        assertTrue(service().start(new QueryRelevance("設計")).await(5_000).postings().isEmpty());
    }

    @Test
    void keepsListsAlreadyReadWhenTimeIsUp() throws Exception {
        CountDownLatch second = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        InternSiteService.Search s = new InternSiteService(new HTMLHandler() {
            @Override
            public PageContent fetch(String url) throws IOException {
                if (ScoreConfig.INTERN_SITE_LISTS.indexOf(url) > 0) {
                    second.countDown();
                    try {
                        release.await();
                    } catch (InterruptedException e) {
                        throw new IOException(e);
                    }
                }
                return HTMLHandler.extract(url, Jsoup.parse(LIST, url));
            }
        }).start(new QueryRelevance("設計"));
        assertTrue(second.await(5, TimeUnit.SECONDS));   // 第一個列表讀完，卡在第二個
        InternSiteService.Result r = s.await(0);
        release.countDown();
        assertEquals(1, r.postings().size());
        assertFalse(r.complete());
    }
}
