package com.example.search.service;

import com.example.search.core.ScoreConfig;
import com.example.search.core.Tree;
import com.example.search.model.SearchResult;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** §6.13 名稱查詢。標題與網址取自 2026-12-24 的實測資料。 */
class NameQueryTest {

    private static Tree tree(String url, String title, String body) {
        Tree t = new Tree(url);
        t.getRoot().setContent(title, "", body);
        t.calculateScore();
        return t;
    }

    private static Tree.NamePage kind(String query, String url, String title, String body) {
        Tree t = tree(url, title, body);
        NameQuery.of(query).orElseThrow().apply(t, "", 1, Tree.NO_FIELD);
        return t.getNamePage();
    }

    @Test
    void fieldsAndSkillsAreNotNames() {
        for (String q : List.of("行銷", "設計", "Python", "PM", "software engineering", "marketing", "資料分析",
                "護理師", "網頁設計", "攝影", "AI", "Rust")) {
            assertTrue(NameQuery.of(q).isEmpty(), q);
        }
        for (String q : List.of("永豐金控", "台積電", "NVIDIA", "soslab", "綠藤生機", "郁方老師實驗室", "nvidia 行銷")) {
            assertTrue(NameQuery.of(q).isPresent(), q);
        }
    }

    @Test
    void queriesLookForOfficialSiteOrLab() {
        assertEquals(List.of("永豐金控 徵才 官網"), NameQuery.of("永豐金控").orElseThrow().queries());
        assertEquals(List.of("soslab 實驗室", "soslab 徵才 官網"), NameQuery.of("soslab").orElseThrow().queries());
        assertEquals(List.of("NVIDIA 徵才 官網"), NameQuery.of("NVIDIA").orElseThrow().queries());   // 字典裡的公司
        assertEquals(List.of("郁方 實驗室"), NameQuery.of("郁方老師實驗室").orElseThrow().queries());
    }

    @Test
    void sameOrganisationUnderOtherNames() {
        assertTrue(NameQuery.variants("永豐金控").containsAll(List.of("永豐銀行", "永豐金", "永豐商業銀行")));
        assertFalse(NameQuery.variants("永豐金控").contains("永豐"));   // 永豐餘是別的公司
        assertTrue(NameQuery.variants("中研院資訊所").contains("中央研究院資訊科學研究所"));
    }

    @Test
    void recognisesOfficialPages() {
        assertEquals(Tree.NamePage.OFFICIAL, kind("永豐金控", "https://careers.sinopac.com/index.html", "永豐金控人才招募", ""));
        assertEquals(Tree.NamePage.OFFICIAL, kind("綠藤生機", "https://www.greenvines.com.tw/pages/join-us",
                "加入我們，讓更多永續選擇在生活中發芽｜綠藤生機工作職缺", ""));
        assertEquals(Tree.NamePage.OFFICIAL, kind("soslab", "http://soslab.nccu.edu.tw/Members.html", "實驗室成員", ""));
        assertEquals(Tree.NamePage.OFFICIAL, kind("郁方老師實驗室", "https://mis2.nccu.edu.tw/en/Faculty/1",
                "郁方 | Department of Management Information Systems, NCCU", ""));
    }

    @Test
    void otherPagesAreNotOfficial() {
        // 求職平台、新聞、學校轉貼
        assertEquals(Tree.NamePage.JOBS, kind("玉山銀行", "https://www.104.com.tw/company/13quahyo", "玉山銀行｜徵才中－104人力銀行", ""));
        assertEquals(Tree.NamePage.JOBS, kind("玉山銀行", "https://cd.nccu.edu.tw/news/view/1356", "【徵才】2026玉山銀行實習計畫 - 政大職涯平台", ""));
        // 官網的舊新聞稿
        assertEquals(Tree.NamePage.JOBS, kind("趨勢科技",
                "https://www.trendmicro.com/zh_tw/about/newsroom/press-releases/2019/2019-03-05.html",
                "加入趨勢科技趁現在! 年度校園徵才活動熱烈開跑 | 趨勢科技 (TW)", ""));
        // 心得文不加分
        assertEquals(Tree.NamePage.NONE, kind("綠藤生機", "https://www.1111.com.tw/x", "綠藤生機實習心得、面試、書審技巧一次看！", ""));
        assertEquals(Tree.NamePage.NONE, kind("永豐金控", "https://www.yfy.com/tw", "永豐餘集團-金融事業群", ""));
    }

    @Test
    void foreignNamesakesAreNotOfficial() {
        assertEquals(Tree.NamePage.NONE, kind("miulab", "https://miulab.com/en/index.html", "Hangzhou Instruments", "laboratory"));
        Tree korean = tree("https://soslab.co", "SOSLAB", "고정형 라이다 솔루션 공급업체 에스오에스랩 회사 소개 채용 정보");
        NameQuery.of("soslab").orElseThrow().apply(korean, "", 1, Tree.NO_FIELD);
        assertEquals(Tree.NamePage.NONE, korean.getNamePage());
        assertTrue(korean.isNonTaiwan());
    }

    @Test
    void officialPageBeatsUnrelatedPageWithHighTreeScore() {
        QueryRelevance rel = new QueryRelevance("永豐金控");
        Tree official = tree("https://www.sinopac.com/hr", "永豐金控人才招募", "需 3 年以上工作經驗\n需 5 年以上工作經驗");
        Tree unrelated = tree("https://www.yourator.co/jobs/1", "暑期實習生招募", "實習 ".repeat(50));
        rel.apply(official, "");
        rel.apply(unrelated, "");
        assertTrue(official.getScore() < 0 && unrelated.getScore() > 0);
        assertEquals(ScoreConfig.NAME_OFFICIAL_BONUS, official.getRankScore(), 1e-9);   // 負分當 0
        assertTrue(official.getRankScore() > unrelated.getRankScore());
        assertEquals("「永豐金控」官方網站", rel.tag(official));
    }

    @Test
    void onlyBestPageOfTheSameSiteKeepsTheFullBonus() {
        Tree a = tree("https://careers.sinopac.com/index.html", "永豐金控人才招募", "實習");
        Tree b = tree("https://careers.sinopac.com/faq.html", "永豐金控人才招募-FAQ", "");
        for (Tree t : List.of(a, b)) new QueryRelevance("永豐金控").apply(t, "");
        NameQuery.limitOfficialPages(List.of(b, a));
        assertEquals(Tree.NamePage.OFFICIAL, a.getNamePage());
        assertEquals(Tree.NamePage.JOBS, b.getNamePage());
    }

    @Test
    void fieldQueriesKeepTheirScore() {
        Tree t = tree("https://a.com", "行銷實習生", "實習");
        new QueryRelevance("行銷").apply(t, "");
        assertNull(t.getNamePage());
        assertEquals(t.getScore() * t.getRankFactor(), t.getRankScore(), 1e-9);
    }

    @Test
    void companyWithField() {
        assertEquals(List.of("永豐金控 徵才 官網"), NameQuery.of("永豐金控 行銷").orElseThrow().queries());
        assertTrue(NameQuery.of("社群 小編").isEmpty());   // 兩個都不是領域，分不出哪個是名稱
        QueryRelevance rel = new QueryRelevance("永豐金控 行銷");
        String body = "實習 ".repeat(10);
        Tree both = tree("https://a.com/1", "永豐金控行銷實習生", body);
        Tree company = tree("https://a.com/2", "永豐金控人事實習生招募", body);
        Tree field = tree("https://a.com/3", "行銷實習生招募", body);
        Tree none = tree("https://a.com/4", "暑期實習生招募", body);
        for (Tree t : List.of(both, company, field, none)) rel.apply(t, "");
        assertTrue(both.getRankScore() > company.getRankScore());
        assertTrue(company.getRankScore() > field.getRankScore());
        assertTrue(field.getRankScore() > none.getRankScore());
    }

    @Test
    void pagesThatOnlyListTheNameRankBelowItsOwnPosting() {
        QueryRelevance rel = new QueryRelevance("資誠");
        Tree list = tree("https://www.example.com/job-radar", "2027 實習職缺｜41 家外商與知名企業・職缺雷達",
                "資誠 實習生\n" + "實習 ".repeat(60));
        Tree posting = tree("https://account.usc.edu.tw/p/1", "資誠聯合會計師事務所審計服務中心一年期實習生招募", "實習 ".repeat(10));
        rel.apply(list, "");
        rel.apply(posting, "");
        assertTrue(list.getScore() > posting.getScore());
        assertEquals(QueryRelevance.ROOT_POSTING, list.getQueryLevel());
        assertEquals(ScoreConfig.NAME_NOT_IN_TITLE_MAX_FACTOR, list.getRankFactor(), 1e-9);
        assertTrue(posting.getRankScore() > list.getRankScore());
    }

    @Test
    void shortNameEnglishNameOrMissingTitleIsNotOnlyListed() {
        String body = "永豐金控 實習生";
        for (Tree t : List.of(
                tree("https://www.facebook.com/x", "職缺統整｜2026 SinoPac 永豐暑期計畫", body),   // 標題寫簡稱、英文名
                tree("https://a.edu.tw/file.pdf", "https://a.edu.tw/file.pdf", body))) {            // PDF 沒有標題
            new QueryRelevance("永豐金控").apply(t, "");
            assertEquals(1, t.getRankFactor(), 1e-9, t.getRoot().getTitle());
        }
    }

    @Test
    void abbreviationsMatchFullNamesBothWays() {
        assertTrue(NameQuery.variants("國網中心").contains("國家高速網路與計算中心"));
        assertTrue(NameQuery.variants("國家衛生研究院").contains("國衛院"));
        assertEquals(Tree.NamePage.OFFICIAL, kind("國網中心", "https://www.nchc.org.tw/Page?itemid=38",
                "人才招募-國家高速網路與計算中心", ""));
        assertEquals(Tree.NamePage.OFFICIAL, kind("工業技術研究院", "https://www.itri.org.tw/career", "加入工研院", ""));
    }

    @Test
    void onlyTheKnownDomainIsOfficial() {
        assertEquals(Tree.NamePage.OFFICIAL, kind("長榮航空", "https://www.evaair.com/zh-tw/careers", "人才招募", "長榮航空"));
        assertEquals(Tree.NamePage.JOBS, kind("長榮航空", "https://www.acda.org.tw/my-post", "長榮航空/飛行機師招募", ""));
        assertEquals(Tree.NamePage.JOBS, kind("KKday", "https://jobboard.example.com/kkday-2", "KKday Jobs & Careers", ""));
    }

    @Test
    void onlyOneOfficialPageUnrelatedToRecruiting() {
        Tree jobs = tree("https://www.nhri.edu.tw/research", "大專生實習-國家衛生研究院", "");
        Tree lab = tree("https://newcore.nhri.edu.tw", "核心儀器設施中心 – 國家衛生研究院", "");
        Tree news = tree("https://ttic.nhri.edu.tw/a", "癌症治療新戰略 – 國家衛生研究院", "");
        List<Tree> all = List.of(jobs, lab, news);
        for (Tree t : all) new QueryRelevance("國家衛生研究院").apply(t, "");
        assertTrue(all.stream().allMatch(t -> t.getNamePage() == Tree.NamePage.OFFICIAL));
        NameQuery.limitOfficialPages(all);
        assertEquals(Tree.NamePage.OFFICIAL, jobs.getNamePage());
        assertEquals(1, all.stream().filter(t -> t != jobs && t.getNamePage() == Tree.NamePage.OFFICIAL).count());
    }

    @Test
    void siteNameInTheTitleIsOfficial() {
        assertEquals(Tree.NamePage.OFFICIAL, kind("王品集團", "https://www.wowprime.com/zh-tw/human-resources/join-us", "加入王品 - 王品集團", ""));
        assertEquals(Tree.NamePage.OFFICIAL, kind("數位發展部", "https://moda.gov.tw", "moda — 數位發展部 Ministry of Digital Affairs", ""));
        // 旗下的新聞站、求職平台、學校網站不算
        assertNotEquals(Tree.NamePage.OFFICIAL, kind("信義房屋", "https://www.sinyinews.com.tw/searchlist", "實習生 - 信義房屋房訊知識", ""));
        assertNotEquals(Tree.NamePage.OFFICIAL, kind("王品集團", "https://tw.linkedin.com/jobs/1", "儲備幹部 - 王品集團", ""));
        assertNotEquals(Tree.NamePage.OFFICIAL, kind("王品集團", "https://a.edu.tw/x", "校外實習 - 王品集團", ""));
    }

    @Test
    void platformCompanyOwnSiteIsOfficialButItsForumIsNot() {
        assertEquals(Tree.NamePage.OFFICIAL, kind("Dcard", "https://about.dcard.tw/career", "徵才介紹｜Dcard 公司官網", ""));
        assertEquals(Tree.NamePage.NONE, kind("Dcard", "https://www.dcard.tw/f/intern/p/1", "【實習】某公司徵實習生 - 實習 forum | Dcard", ""));
        assertEquals(Tree.NamePage.JOBS, kind("Dcard", "https://www.dcard.tw/f/job/p/2", "Dcard 徵才 - 工作 forum | Dcard", ""));
    }

    @Test
    void officialResultsMoveToTheFront() {
        SearchResult news = new SearchResult("緯創擴大徵才 - 新聞", "https://www.example.com/1", "", "", 0.9, 1);
        SearchResult board = new SearchResult("緯創資通｜104人力銀行", "https://www.104.com.tw/company/1", "", "", 0.8, 2);
        SearchResult official = new SearchResult("地區", "https://jobs.wistron.com/career/zh-tw", "緯創資通", "", 0.1, 9);
        assertEquals(List.of(official, news, board),
                NameQuery.of("緯創").orElseThrow().officialFirst(List.of(news, board, official)));
    }
}
