package com.example.search.core;

import com.example.search.core.Keyword;
import com.example.search.core.ScoreConfig;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class KeywordCounterTest {

    private static Keyword kw(String term) {
        return ScoreConfig.KEYWORDS.stream().filter(k -> k.term().equals(term)).findFirst().orElseThrow();
    }

    private static Map<Keyword, Integer> count(String raw) {
        return KeywordCounter.DEFAULT.count(TextNormalizer.normalize(raw));
    }

    @Test
    void longerChineseKeywordWins() {
        Map<Keyword, Integer> c = count("2027 暑期實習計畫，歡迎實習生加入");
        assertEquals(1, c.get(kw("暑期實習")));
        assertEquals(1, c.get(kw("實習生")));
        assertNull(c.get(kw("實習")), "「暑期實習」「實習生」用掉的字不能再算「實習」");
    }

    @Test
    void longerEnglishKeywordWins() {
        Map<Keyword, Integer> c = count("Summer Internship 2027. Another internship here.");
        assertEquals(1, c.get(kw("summer internship")));
        assertEquals(1, c.get(kw("internship")));
        assertNull(c.get(kw("intern")));
    }

    @Test
    void englishUsesWordBoundary() {
        Map<Keyword, Integer> c = count("internal tools, international team, interns");
        assertNull(c.get(kw("intern")));
        assertEquals(1, count("We hire an intern").get(kw("intern")));
        assertEquals(1, count("實習intern職缺").get(kw("intern")), "中文字旁邊也算邊界");
    }

    @Test
    void fullWidthIsNormalized() {
        assertEquals(1, count("ＩＮＴＥＲＮ wanted").get(kw("intern")));
    }

    @Test
    void phraseAllowsAnyWhitespace() {
        assertEquals(1, count("How  to\napply").get(kw("how to apply")));
    }

    @Test
    void bodyCapIsAppliedInScore() {
        var kc = new com.example.search.core.KeywordCount(1, 1, 25);
        // 3 × (3·1 + 2·1 + min(25,10)) = 45
        assertEquals(45.0, kc.score(3), 1e-9);
    }

    @Test
    void headAndBodyAreCapped() {
        Keyword k = kw("實習");   // w = 3
        // 3·1 + 2·min(47, 5) + min(30, 10) = 23
        assertEquals(3 * 23, new KeywordCount(1, 47, 30).score(k.weight()), 1e-9);
        assertEquals(3 * (2 * 4), new KeywordCount(0, 4, 0).score(k.weight()), 1e-9);
    }
}
