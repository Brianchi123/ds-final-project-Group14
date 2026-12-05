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
    void prefLevelFirstThenScore() {
        BoManager bo = new BoManager();
        bo.add(tree("https://high-score.com", 9, 0));
        bo.add(tree("https://match-low.com", 6, 1));
        bo.add(tree("https://match-high.com", 8, 1));
        assertEquals(List.of("https://match-high.com", "https://match-low.com", "https://high-score.com"),
                urls(bo.rank()));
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
    void queryLevelComesBeforePrefLevelAndScore() {
        BoManager bo = new BoManager();
        Tree listing = tree("https://listing.com", 9, 1);   // 分數高、符合偏好，但查詢詞只在內文
        listing.setQueryLevel(1);
        Tree specific = tree("https://specific.com", 2, 0);  // 標題就有查詢詞
        specific.setQueryLevel(2);
        bo.add(listing);
        bo.add(specific);
        assertEquals(List.of("https://specific.com", "https://listing.com"), urls(bo.rank()));
    }
}
