package com.example.search.service;

import com.example.search.core.Node;
import com.example.search.core.Tree;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RelatedTermExtractorTest {

    private final RelatedTermExtractor extractor = new RelatedTermExtractor();

    private static Tree site(String url, String body, String... childBodies) {
        Tree t = new Tree(url);
        t.getRoot().setContent("", "", body);
        for (int i = 0; i < childBodies.length; i++) {
            Node c = new Node(url + "/p" + i, 1);
            c.setContent("", "", childBodies[i]);
            t.getRoot().addChild(c);
        }
        return t;
    }

    private List<String> terms(List<Tree> trees, String... query) {
        return extractor.extract(trees, Set.of(query)).stream().map(RelatedTermExtractor.Term::term).toList();
    }

    @Test
    void keepsLongerTermWhenDfIsTheSame() {
        List<Tree> trees = List.of(
                site("https://a.com", "數位行銷專員"), site("https://b.com", "負責數位行銷"),
                site("https://c.com", "數位行銷企劃"));
        List<String> t = terms(trees, "行銷");
        assertTrue(t.contains("數位行銷"), t.toString());
        assertFalse(t.contains("數位行"), t.toString());
        assertFalse(t.contains("位行銷"), t.toString());
        assertFalse(t.contains("數位"), t.toString());   // df 都是 3，被「數位行銷」包含
    }

    @Test
    void shortTermWithHigherDfIsKept() {
        List<Tree> trees = List.of(
                site("https://a.com", "數位行銷"), site("https://b.com", "數位行銷"),
                site("https://c.com", "數位行銷"), site("https://d.com", "數位轉型"));
        List<String> t = terms(trees, "行銷");
        assertEquals("數位", t.get(0));   // df 4
        assertTrue(t.contains("數位行銷"));
    }

    @Test
    void filtersQueryKeywordsDictionaryStopwordsAndNumbers() {
        String body = "行銷實習 暑期實習 台北 我們公司 2027 summer internship marketing intern 社群經營";
        List<Tree> trees = List.of(site("https://a.com", body), site("https://b.com", body), site("https://c.com", body));
        List<String> t = terms(trees, "行銷", "marketing");
        assertEquals(List.of("社群經營"), t.stream().filter(s -> !s.equals("社群") && !s.equals("經營")).toList());
        for (String bad : List.of("行銷", "行銷實習", "實習", "暑期", "台北", "我們", "2027", "summer", "marketing",
                "marketing intern", "銷實")) {
            assertFalse(t.contains(bad), bad + " 不應該是相關詞：" + t);
        }
    }

    @Test
    void genericWordsAndBrokenNgramsAreDropped() {
        // 2026-12-17「設計」「行銷」的相關詞：參與、協助、團隊、的工、個月、university、english
        String body = "參與專案 協助團隊 個月 設計的工作 作品集 university english email copyright 作品集";
        List<Tree> trees = List.of(site("https://a.com", body), site("https://b.com", body), site("https://c.com", body));
        List<String> t = terms(trees, "設計");
        assertTrue(t.contains("作品集"), t.toString());
        for (String bad : List.of("參與", "協助", "團隊", "個月", "的工", "計的", "university", "english", "email",
                "copyright")) {
            assertFalse(t.contains(bad), bad + " 不應該是相關詞：" + t);
        }
        assertTrue(RelatedTermExtractor.isNoise("的工", Set.of()));
        assertTrue(RelatedTermExtractor.isNoise("個月", Set.of()));
        assertFalse(RelatedTermExtractor.isNoise("作品集", Set.of()));
    }

    @Test
    void dfCountsSitesNotPages() {
        // 同一個網站的 root 與 5 個子頁都有「隱私權」，只算 1 個網站
        Tree noisy = site("https://a.com", "社群經營 隱私權", "隱私權", "隱私權", "隱私權", "隱私權", "隱私權");
        List<Tree> trees = List.of(noisy, site("https://b.com", "社群經營"), site("https://c.com", "社群經營"));
        List<String> t = terms(trees, "行銷");
        assertTrue(t.contains("社群經營"), t.toString());
        assertFalse(t.contains("隱私權"), t.toString());
    }

    @Test
    void englishPhrasesSkipStopwords() {
        String body = "Experience with SEO tools and content strategy. Google Analytics for the team.";
        List<Tree> trees = List.of(site("https://a.com", body), site("https://b.com", body), site("https://c.com", body));
        List<String> t = terms(trees, "marketing");
        assertTrue(t.contains("content strategy"), t.toString());
        assertTrue(t.contains("google analytics"), t.toString());
        assertTrue(t.contains("seo tools"), t.toString());
        assertFalse(t.stream().anyMatch(s -> s.startsWith("the ") || s.endsWith(" the") || s.equals("for")), t.toString());
    }

    @Test
    void onlyTopTenTreesAndMaxEightTerms() {
        List<Tree> trees = new ArrayList<>();
        String body = "社群經營 品牌企劃 內容策略 數據分析 廣告投放 活動企劃 文案撰寫 影音剪輯 市場調查 公關新聞";
        for (int i = 0; i < 10; i++) trees.add(site("https://s" + i + ".com", body));
        for (int i = 0; i < 5; i++) trees.add(site("https://late" + i + ".com", "只在後面出現的詞"));
        List<String> t = terms(trees, "行銷");
        assertEquals(8, t.size());
        assertFalse(t.stream().anyMatch(s -> s.contains("後面")), t.toString());
        // df 相同時字數多的在前
        assertTrue(t.get(0).length() >= t.get(7).length());
    }

    @Test
    void failedPagesAreIgnored() {
        Tree t = new Tree("https://a.com");
        t.getRoot().markFailed("HTTP 403");
        assertTrue(RelatedTermExtractor.pages(List.of(t)).isEmpty());
    }
}
