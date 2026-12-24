package com.example.search.service;

import com.example.search.core.ScoreConfig;
import com.example.search.core.Tree;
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
        NameQuery.of(query).orElseThrow().apply(t, "");
        return t.getNamePage();
    }

    @Test
    void fieldsAndSkillsAreNotNames() {
        for (String q : List.of("行銷", "設計", "Python", "PM", "software engineering", "marketing", "資料分析",
                "nvidia 行銷", "護理師", "網頁設計", "攝影", "AI", "Rust")) {
            assertTrue(NameQuery.of(q).isEmpty(), q);
        }
        for (String q : List.of("永豐金控", "台積電", "NVIDIA", "soslab", "綠藤生機", "郁方老師實驗室")) {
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
        NameQuery.of("soslab").orElseThrow().apply(korean, "");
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
}
