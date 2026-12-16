package com.example.search.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BoManagerTest {

    private static Tree tree(String url, int hourlyCount, int prefLevel) {
        Tree t = new Tree(url);
        t.getRoot().setContent("", "", "時薪 ".repeat(hourlyCount));
        t.setPrefLevel(prefLevel);
        t.calculateScore();
        return t;
    }

    private static List<String> urls(List<Tree> trees) {
        return trees.stream().map(t -> t.getRoot().getUrl()).toList();
    }

    @Test
    void sortsByScoreWhenNoPreference() {
        BoManager bo = new BoManager();
        bo.add(tree("https://low.com", 1, 0));
        bo.add(tree("https://high.com", 5, 0));
        bo.add(tree("https://mid.com", 3, 0));
        assertEquals(List.of("https://high.com", "https://mid.com", "https://low.com"), urls(bo.rank()));
    }

    @Test
    void preferenceFactorMultipliesScore() {
        BoManager bo = new BoManager();
        Tree plain = tree("https://plain.com", 9, 0);
        Tree match = tree("https://match.com", 8, 1);
        match.setPrefFactor(ScoreConfig.PREF_MATCH_FACTOR);
        bo.add(plain);
        bo.add(match);
        // 先確認前提：符合偏好、分數稍低的樹，乘上係數後超過分數稍高的樹
        assertTrue(match.getScore() < plain.getScore());
        assertTrue(match.getScore() * ScoreConfig.PREF_MATCH_FACTOR > plain.getScore());
        assertEquals(List.of("https://match.com", "https://plain.com"), urls(bo.rank()));
    }

    @Test
    void noQueryMeansFactorOne() {
        Tree t = tree("https://stage2.com", 5, 0);
        assertEquals(Tree.NO_QUERY, t.getQueryLevel());
        assertEquals(1.0, t.getRankFactor(), 1e-9);
        assertEquals(t.getScore(), t.getRankScore(), 1e-9);
    }

    @Test
    void failedRootsGoLast() {
        BoManager bo = new BoManager();
        Tree failed = new Tree("https://careers.failed.com");
        failed.getRoot().markFailed("HTTP 403");
        failed.calculateScore();
        bo.add(failed);
        Tree negative = new Tree("https://negative.com");
        negative.getRoot().setContent("心得", "", "");
        negative.calculateScore();
        bo.add(negative);
        assertEquals(List.of("https://negative.com", "https://careers.failed.com"), urls(bo.rank()));
    }

    @Test
    void allResultsRankedTogetherByRankScore() {
        // §6.10：不再分層。分數高很多的總表（查詢詞只在內文，×0.5）可以排在標題含查詢詞、分數低的頁面前面，
        // 但分數差不多時，標題含查詢詞的頁面在前。
        Tree listing = tree("https://listing.com", 10, 0);
        listing.setQueryLevel(1);
        Tree specific = tree("https://specific.com", 1, 0);
        specific.setQueryLevel(2);
        Tree close = tree("https://close.com", 8, 0);
        close.setQueryLevel(2);
        BoManager bo = new BoManager();
        bo.add(specific);
        bo.add(listing);
        bo.add(close);
        assertEquals(listing.getScore() * ScoreConfig.queryFactor(1), listing.getRankScore(), 1e-9);
        assertTrue(listing.getRankScore() > specific.getRankScore());
        assertTrue(listing.getScore() > close.getScore() && close.getRankScore() > listing.getRankScore());
        assertEquals(List.of("https://close.com", "https://listing.com", "https://specific.com"), urls(bo.rank()));
    }

    @Test
    void negativeScoreIsDividedSoLowFactorStillRanksLower() {
        Tree inTitle = new Tree("https://a.com");
        inTitle.getRoot().setContent("心得", "", "");
        inTitle.calculateScore();
        inTitle.setQueryLevel(2);
        Tree absent = new Tree("https://b.com");
        absent.getRoot().setContent("心得", "", "");
        absent.calculateScore();
        absent.setQueryLevel(0);
        assertTrue(absent.getScore() < 0);
        assertEquals(absent.getScore() / ScoreConfig.queryFactor(0), absent.getRankScore(), 1e-9);
        BoManager bo = new BoManager();
        bo.add(absent);
        bo.add(inTitle);
        assertEquals(List.of("https://a.com", "https://b.com"), urls(bo.rank()));
    }

    @Test
    void expiredAnnouncementIsMultipliedByExpiredFactor() {
        Tree fresh = tree("https://tdri.org.tw/2026", 5, 0);
        Tree old = tree("https://ntut.edu.tw/2025", 6, 0);
        fresh.setQueryLevel(3);
        old.setQueryLevel(3);
        old.setExpiredYear(2025);
        assertEquals(ScoreConfig.EXPIRED_FACTOR, old.getRankFactor(), 1e-9);
        assertEquals(old.getScore() * ScoreConfig.EXPIRED_FACTOR, old.getRankScore(), 1e-9);
        BoManager bo = new BoManager();
        bo.add(old);
        bo.add(fresh);
        assertTrue(old.getScore() > fresh.getScore());
        assertEquals(List.of("https://tdri.org.tw/2026", "https://ntut.edu.tw/2025"), urls(bo.rank()));
    }
}
