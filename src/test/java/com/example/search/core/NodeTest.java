package com.example.search.core;

import com.example.search.service.HTMLHandler;
import com.example.search.service.PageContent;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.*;

class NodeTest {

    private static Keyword kw(String term) {
        return ScoreConfig.KEYWORDS.stream().filter(k -> k.term().equals(term)).findFirst().orElseThrow();
    }

    @Test
    void nodeScoreFollowsFormula() {
        Node n = new Node("https://example.com/page", 0);
        n.setContent("暑期實習計畫", "應徵方式", "不限科系，實習津貼每月兩萬。需 2 年以上經驗。");
        // 暑期實習 title1 → 3×3 = 9
        // 應徵方式 head1   → 2×2 = 4
        // 不限科系 body1   → 3×1 = 3
        // 實習津貼 body1   → 2×1 = 2
        // 年資句 1 句      → −5
        assertEquals(13.0, n.calculateNodeScore(), 1e-9);
        assertEquals(1, n.getExpCount());
        assertEquals(4, n.getKeywordCounts().size());
        assertEquals(0, n.getDomainBonus());
    }

    @Test
    void failedNodeScoresZero() {
        Node n = new Node("https://careers.example.com", 0);
        n.markFailed("HTTP 403");
        assertEquals(0, n.calculateNodeScore());
        assertFalse(n.isFetched());
    }

    @Test
    void domainBonusOnlyForRoot() {
        assertEquals(20, new Node("https://careers.example.com", 0).getDomainBonus());
        assertEquals(0, new Node("https://careers.example.com/a", 1).getDomainBonus());
    }

    @Test
    void scoresHtmlFixtureByPosition() throws IOException {
        PageContent pc;
        try (InputStream in = NodeTest.class.getResourceAsStream("/html/intern-en.html")) {
            pc = HTMLHandler.extract("https://x.com", Jsoup.parse(in, null, "https://x.com"));
        }
        Node n = new Node("https://x.com", 0);
        n.setContent(pc.title(), pc.headText(), pc.bodyText());
        n.calculateNodeScore();

        var counts = n.getKeywordCounts();
        assertEquals(1, counts.get(kw("summer internship")).getTitle());
        assertEquals(1, counts.get(kw("intern")).getHead());
        assertEquals(0, counts.get(kw("intern")).getBody(), "h1 與 script 不算進內文");
        // summer internship 9 + intern head 6 + stipend 2 + responsibilities 2 + how to apply 2 = 21
        assertEquals(21.0, n.getNodeScore(), 1e-9);
    }
}
