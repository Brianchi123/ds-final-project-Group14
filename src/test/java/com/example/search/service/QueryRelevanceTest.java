package com.example.search.service;

import com.example.search.core.Node;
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
    void levelsByWhereTheQueryAppears() {
        QueryRelevance q = new QueryRelevance("行銷");
        assertEquals(2, q.level(tree("行銷實習生", "", ""), ""));
        assertEquals(2, q.level(tree("職缺", "Marketing Intern", ""), ""));   // 翻譯、不分大小寫
        assertEquals(1, q.level(tree("2027 實習職缺總表", "", "行銷、財務、工程"), ""));
        assertEquals(1, q.level(tree("實習職缺", "", ""), "數位行銷實習"));      // Tavily 摘要
        assertEquals(0, q.level(tree("實習職缺", "", "財務、工程"), ""));
    }

    @Test
    void englishUsesWordBoundary() {
        QueryRelevance q = new QueryRelevance("PM");
        assertEquals(0, q.level(tree("Internship", "", "Starts at 3pm, apply now"), ""));
        assertEquals(2, q.level(tree("PM Intern", "", ""), ""));
    }

    @Test
    void depth1ChildrenCountAsBody() {
        Tree t = tree("實習計畫", "", "介紹");
        Node c = new Node("https://example.com/jobs", 1);
        c.setContent("職缺", "行銷企劃實習生", "");
        t.getRoot().addChild(c);
        assertEquals(1, new QueryRelevance("行銷").apply(t, ""));
        assertEquals(1, t.getQueryLevel());
    }

    @Test
    void tags() {
        QueryRelevance q = new QueryRelevance("行銷");
        assertEquals("標題含「行銷」", q.tag(2));
        assertEquals("內文提到「行銷」", q.tag(1));
        assertEquals("未提到「行銷」", q.tag(0));
    }
}
