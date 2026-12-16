package com.example.search.service;

import com.example.search.core.Node;
import com.example.search.core.ScoreConfig;
import com.example.search.core.Tree;
import com.example.search.model.Period;
import com.example.search.model.Region;
import com.example.search.model.UserPreference;
import com.example.search.service.PreferenceMatcher.State;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PreferenceMatcherTest {

    private final PreferenceMatcher matcher = new PreferenceMatcher();

    /** 一棵分數夠高（核心詞 + 網域加分）的樹，內文含 text。 */
    private static Tree tree(String text) {
        Tree t = new Tree("https://careers.example.com/intern");
        t.getRoot().setContent("實習生招募", "", text);
        t.calculateScore();
        assertTrue(t.getScore() >= 10, "測試用的樹分數要夠高");
        return t;
    }

    private static UserPreference pref(Region r, Period p) {
        return new UserPreference(r, p);
    }

    private State region(String text) {
        return matcher.match(tree(text), "", pref(Region.TAIPEI, Period.ANY)).region();
    }

    @Test
    void newTaipeiIsNotTaipei() {
        // 長詞優先：新北市不會被當成台北；新北和台北同在北部，所以是鄰近，不是符合
        assertEquals(State.NEARBY, region("工作地點：新北市板橋區"));
        assertEquals(State.NEARBY, region("Location: New Taipei City"));
        assertEquals(State.MATCH, region("Location: Taipei"));
        assertEquals(State.MATCH, region("工作地點：臺北市內湖區"));
        assertEquals(State.UNKNOWN, region("工作地點請洽人資"));
    }

    @Test
    void nearbyCityIsNeutral() {
        PreferenceMatcher.Result r = matcher.match(tree("工作地點：新北市板橋區"), "", pref(Region.TAIPEI, Period.ANY));
        assertEquals(State.NEARBY, r.region());
        assertEquals(1.0, r.factor(), 1e-9);
        assertEquals(0, r.prefLevel());
        assertEquals(List.of("鄰近：新北"), r.tags());
        // 不同區域才是衝突
        PreferenceMatcher.Result far = matcher.match(tree("工作地點：高雄市"), "", pref(Region.TAIPEI, Period.ANY));
        assertEquals(State.CONFLICT, far.region());
        assertEquals(List.of("地區不符"), far.tags());
    }

    @Test
    void wholeRegionMatchesAnyCityInIt() {
        PreferenceMatcher.Result r = matcher.match(tree("工作地點：彰化縣員林市"), "", pref(Region.CENTRAL, Period.ANY));
        assertEquals(State.MATCH, r.region());
        assertEquals(List.of("彰化 ✓"), r.tags());   // 標籤寫比對到的縣市
        assertEquals(State.CONFLICT, matcher.match(tree("工作地點：台北市"), "", pref(Region.CENTRAL, Period.ANY)).region());
        assertEquals(State.MATCH, matcher.match(tree("地點：金門縣"), "", pref(Region.ISLANDS, Period.ANY)).region());
    }

    @Test
    void newCitiesAreRecognised() {
        assertEquals(State.MATCH, matcher.match(tree("地點：花蓮"), "", pref(Region.HUALIEN, Period.ANY)).region());
        assertEquals(State.MATCH, matcher.match(tree("Location: Chiayi"), "", pref(Region.CHIAYI, Period.ANY)).region());
        // 竹南在苗栗（中部），不是新竹（北部）
        assertEquals(State.CONFLICT, matcher.match(tree("地點：竹南"), "", pref(Region.HSINCHU, Period.ANY)).region());
    }

    @Test
    void remoteHasNoNeighbours() {
        assertEquals(State.CONFLICT, matcher.match(tree("地點：台北"), "", pref(Region.REMOTE, Period.ANY)).region());
    }

    @Test
    void pageListingSeveralRegionsIncludingChosenMatches() {
        assertEquals(State.MATCH, region("地點：台北、台中、高雄"));
    }

    @Test
    void periodSynonymsUseRegexAndWordBoundary() {
        UserPreference semester = pref(Region.ANY, Period.SEMESTER);
        assertEquals(State.MATCH, matcher.match(tree("每週三天，配合課表"), "", semester).period());
        assertEquals(State.CONFLICT, matcher.match(tree("Summer program"), "", semester).period());
        // summers 不是 summer（字邊界），也沒有其他期別詞
        assertEquals(State.UNKNOWN, matcher.match(tree("two summers ago"), "", semester).period());
    }

    @Test
    void prefLevelAndTags() {
        PreferenceMatcher.Result r = matcher.match(tree("台北辦公室，暑假兩個月"), "",
                pref(Region.TAIPEI, Period.SEMESTER));
        assertEquals(0, r.prefLevel());   // 地區 MATCH +1、期別 CONFLICT −1
        assertEquals(ScoreConfig.PREF_MATCH_FACTOR * ScoreConfig.PREF_CONFLICT_FACTOR, r.factor(), 1e-9);
        assertEquals(List.of("台北 ✓", "期別不符"), r.tags());

        PreferenceMatcher.Result unknown = matcher.match(tree("台北辦公室"), "", pref(Region.TAIPEI, Period.SUMMER));
        assertEquals(1, unknown.prefLevel());
        assertEquals(ScoreConfig.PREF_MATCH_FACTOR, unknown.factor(), 1e-9);   // 未標示 ×1
        assertEquals(List.of("台北 ✓", "期別未標示"), unknown.tags());
    }

    @Test
    void tavilySnippetCounts() {
        PreferenceMatcher.Result r = matcher.match(tree("沒有地點"), "工作地點：高雄", pref(Region.KAOHSIUNG, Period.ANY));
        assertEquals(State.MATCH, r.region());
    }

    @Test
    void looksAtDepth1ChildrenOnlyWhenRootHasNothing() {
        Tree t = new Tree("https://careers.example.com/intern");
        t.getRoot().setContent("實習生招募", "", "實習計畫介紹");
        Node child = new Node("https://careers.example.com/intern/tw", 1);
        child.setContent("職缺", "", "地點：台南");
        t.getRoot().addChild(child);
        t.calculateScore();
        assertEquals(State.CONFLICT, matcher.match(t, "", pref(Region.TAIPEI, Period.ANY)).region());

        // root 已經寫了台北，就不看子頁面
        t.getRoot().setContent("實習生招募", "", "地點：台北");
        t.calculateScore();
        assertEquals(State.MATCH, matcher.match(t, "", pref(Region.TAIPEI, Period.ANY)).region());
    }

    @Test
    void lowScoreTreeIsNotPushedUp() {
        Tree low = new Tree("https://blog.example.com/post");
        low.getRoot().setContent("實習心得", "", "台北 暑假");
        low.calculateScore();
        assertTrue(low.getScore() < 10);
        PreferenceMatcher.Result r = matcher.apply(low, "", pref(Region.TAIPEI, Period.SUMMER));
        assertEquals(0, r.prefLevel());
        assertEquals(0, low.getPrefLevel());
        assertEquals(1.0, low.getPrefFactor(), 1e-9);
        // 標籤照樣顯示
        assertEquals(List.of("台北 ✓", "暑期 ✓"), r.tags());
    }

    @Test
    void noPreferenceMeansLevelZeroAndNoTags() {
        PreferenceMatcher.Result r = matcher.match(tree("台北"), "", UserPreference.NONE);
        assertEquals(0, r.prefLevel());
        assertEquals(1.0, r.factor(), 1e-9);
        assertTrue(r.tags().isEmpty());
    }
}
