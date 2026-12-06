package com.example.search.service;

import com.example.search.core.Node;
import com.example.search.core.ScoreConfig;
import com.example.search.core.Tree;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class QueryRelevanceTest {

    private static Tree tree(String title, String head, String body) {
        Tree t = new Tree("https://example.com");
        t.getRoot().setContent(title, head, body);
        return t;
    }

    @Test
    void termsIncludeDictionaryTranslation() {
        assertEquals(Set.of("行銷", "marketing"), QueryRelevance.terms(" 行銷 "));
        assertEquals(Set.of("Marketing", "行銷"), QueryRelevance.terms("Marketing"));
        assertEquals(Set.of("咖啡師"), QueryRelevance.terms("咖啡師"));
    }

    @Test
    void postingLineMeansQueryAndInternOnTheSameLine() {
        QueryRelevance q = new QueryRelevance("行銷");
        assertEquals(3, q.level(tree("行銷實習生", "", ""), ""));
        assertEquals(3, q.level(tree("職缺", "Marketing Intern", ""), ""));                 // 翻譯、不分大小寫
        assertEquals(3, q.level(tree("2027 實習職缺總表", "", "財務實習\n【明基】電商與數位行銷實習生"), ""));
        // 提到行銷，但沒有和實習詞同一行
        assertEquals(1, q.level(tree("2027 實習職缺總表", "", "行銷、財務、工程"), ""));
        assertEquals(1, q.level(tree("實習職缺", "", ""), "數位行銷"));                    // Tavily 摘要
        assertEquals(0, q.level(tree("實習職缺", "", "財務、工程"), ""));
    }

    @Test
    void longSentenceIsNotAPostingLine() {
        // 心得文的長句子：同一行有 PM 和 intern，但超過 POSTING_LINE_MAX_CHARS
        QueryRelevance q = new QueryRelevance("PM");
        String essay = "我在大三暑假拿到第一份 PM intern offer，以下分享整個面試準備的過程與心得，希望對大家有幫助";
        assertTrue(essay.length() > ScoreConfig.POSTING_LINE_MAX_CHARS);
        assertEquals(1, q.level(tree("面試經驗分享", "", essay), ""));
        assertEquals(3, q.level(tree("職缺列表", "", "SurveyCake PM Intern（暑期）"), ""));

        // 網頁讀不到時用 Tavily 摘要：摘要沒有分行，不套用長度限制
        Tree fb = new Tree("https://www.threads.com/@x/post/1");
        fb.getRoot().setFallbackContent("已經陸續有公司釋出實習消息了", essay, "HTTP 403", "Tavily content");
        assertEquals(3, q.level(fb, ""));
    }

    @Test
    void relevanceTermsOverrideTranslation() {
        // 行政：不用 administration（會比對到 Tourism Administration）
        assertEquals(Set.of("行政", "administrative", "admin"), QueryRelevance.terms("行政"));
        QueryRelevance admin = new QueryRelevance("行政");
        assertEquals(0, admin.level(tree("Tourism Administration internship", "", ""), ""));
        assertEquals(3, admin.level(tree("Admin Intern", "", ""), ""));
        // PM：產品經理、Product Management 也算
        assertEquals(3, new QueryRelevance("PM").level(tree("Product Management Intern", "", ""), ""));
        assertEquals(3, new QueryRelevance("pm").level(tree("產品經理實習生", "", ""), ""));
        // 資料分析：數據分析也算
        assertEquals(3, new QueryRelevance("資料分析").level(tree("數據分析實習生", "", ""), ""));
    }

    @Test
    void siteNameInTitleDoesNotCount() {
        // 逢甲行銷系的「企業實習」頁：行銷只在網站名稱那一段
        QueryRelevance q = new QueryRelevance("行銷");
        assertEquals(1, q.level(tree("企業實習 | 逢甲大學-行銷學系", "", "行銷系招生總覽\n企業實習"), ""));
        assertEquals(3, q.level(tree("行銷實習生 - 某某公司", "", ""), ""));
    }

    @Test
    void englishUsesWordBoundary() {
        QueryRelevance q = new QueryRelevance("PM");
        assertEquals(0, q.level(tree("Internship", "", "Starts at 3pm, apply now"), ""));
        assertEquals(3, q.level(tree("PM Intern", "", ""), ""));
        // internal 不是 intern
        assertEquals(1, q.level(tree("PM internal tools", "", ""), ""));
    }

    @Test
    void postingOnlyInChildIsLevel2() {
        Tree t = tree("實習計畫", "", "介紹");
        Node c = new Node("https://example.com/jobs", 1);
        c.setContent("職缺", "行銷企劃實習生", "");
        t.getRoot().addChild(c);
        assertEquals(2, new QueryRelevance("行銷").apply(t, ""));
        assertEquals(2, t.getQueryLevel());
    }

    @Test
    void unverifiedRootGetsExtraFactor() {
        Tree t = new Tree("https://www.1111.com.tw/search/job?ks=行銷");
        t.getRoot().setFallbackContent("「行銷｜學生實習」職缺", "行銷實習生 招募中", "內容過少", "Tavily content");
        t.calculateScore();
        new QueryRelevance("行銷").apply(t, "");
        assertTrue(t.isUnverified());
        assertEquals(3, t.getQueryLevel());
        assertEquals(ScoreConfig.queryFactor(3) * ScoreConfig.UNVERIFIED_FACTOR, t.getRankFactor(), 1e-9);
    }

    @Test
    void tags() {
        QueryRelevance q = new QueryRelevance("行銷");
        assertEquals("有「行銷」實習", q.tag(3, false));
        assertEquals("子頁有「行銷」實習", q.tag(2, false));
        assertEquals("提到「行銷」", q.tag(1, false));
        assertEquals("未提到「行銷」", q.tag(0, false));
        assertEquals("有「行銷」實習（網頁讀不到，依搜尋摘要）", q.tag(3, true));
    }
}
