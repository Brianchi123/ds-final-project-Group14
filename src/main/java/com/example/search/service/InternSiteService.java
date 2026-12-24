package com.example.search.service;

import com.example.search.core.ScoreConfig;
import com.example.search.core.UrlNormalizer;
import com.example.search.model.SearchResult;
import org.jsoup.nodes.Element;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * §5.4 直接讀取的實習站（{@link ScoreConfig#INTERN_SITE_NAME}）：用 Jsoup 讀公開的職缺列表，
 * 挑出職稱同時有查詢詞與實習詞的職缺，加進候選。計分、排序和 Tavily 的結果一樣。
 * 列表頁用 HTMLHandler 讀，所以有快取與同網站的節流。
 */
public class InternSiteService {

    /** complete 是 false 時，有列表頁讀不到，postings 可能不完整。 */
    public record Result(List<SearchResult> postings, boolean complete) {
    }

    private final HTMLHandler handler;

    public InternSiteService(HTMLHandler handler) {
        this.handler = handler;
    }

    /**
     * 在背景開始讀列表（和 Tavily 查詢同時進行），結果用 {@link Search#await} 取。
     */
    public Search start(QueryRelevance relevance) {
        Search s = new Search();
        Thread t = new Thread(() -> {
            for (String list : ScoreConfig.INTERN_SITE_LISTS) s.read(list, relevance);
            s.done.countDown();
        }, "intern-site");
        t.setDaemon(true);
        t.start();
        return s;
    }

    /** 進行中的讀取；found、failed 由讀取執行緒寫、等待端讀，所以都在 this 的鎖裡。 */
    public final class Search {
        private final CountDownLatch done = new CountDownLatch(1);
        private final Map<String, SearchResult> found = new LinkedHashMap<>();
        private boolean failed;

        private void read(String list, QueryRelevance relevance) {
            try {
                List<SearchResult> rs = postings(handler.fetch(list), relevance);
                synchronized (this) {
                    for (SearchResult r : rs) found.putIfAbsent(UrlNormalizer.normalize(r.url()), r);
                }
            } catch (IOException | RuntimeException e) {   // 讀不到的列表頁略過，不影響其他列表
                synchronized (this) {
                    failed = true;
                }
            }
        }

        /**
         * 最多等 timeoutMs，回傳符合查詢的職缺，最多 {@link ScoreConfig#INTERN_SITE_MAX_POSTINGS} 筆，依列表順序。
         * 超過時限時用已經讀到的列表（complete = false）；沒讀完的在背景讀完並存進快取，下次搜尋就有。
         * tavilyRank 是 0（不是 Tavily 找到的）；content 是地區與待遇。
         */
        public Result await(long timeoutMs) {
            boolean finished = false;
            try {
                finished = done.await(Math.max(0, timeoutMs), TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            synchronized (this) {
                return new Result(found.values().stream().limit(ScoreConfig.INTERN_SITE_MAX_POSTINGS).toList(),
                        finished && !failed);
            }
        }
    }

    private static List<SearchResult> postings(PageContent page, QueryRelevance relevance) {
        List<SearchResult> out = new ArrayList<>();
        for (Element row : page.document().select(ScoreConfig.INTERN_SITE_ROW)) {
            Element link = row.selectFirst(ScoreConfig.INTERN_SITE_LINK);
            String job = link.attr("title").strip();
            if (!relevance.isPostingTitle(job)) continue;
            Element company = link.selectFirst(ScoreConfig.INTERN_SITE_COMPANY);
            // 用全形括號：網站名稱用「 - 」「|」切開，公司名會被當成另一段（§6.11、DuplicateFolder）
            String title = company == null ? job : job + "（" + company.text().strip() + "）";
            String details = ScoreConfig.INTERN_SITE_DETAILS.stream().map(s -> row.select(s).text().strip())
                    .filter(s -> !s.isEmpty()).collect(Collectors.joining("・"));
            out.add(new SearchResult(title, link.absUrl("href"), details, "", 0, 0));
        }
        return out;
    }
}
