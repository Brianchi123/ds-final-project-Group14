package com.example.search.service;

import com.example.search.core.DictionaryMatcher;
import com.example.search.core.Node;
import com.example.search.core.ScoreConfig;
import com.example.search.core.TextNormalizer;
import com.example.search.core.Tree;
import com.example.search.model.Period;
import com.example.search.model.Region;
import com.example.search.model.UserPreference;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * §6.8 偏好比對：判斷一棵樹符不符合使用者選的地區與期別。
 * <ul>
 *   <li>比對範圍：root 的 title、h1～h3、內文，加上 Tavily 摘要；root 比對不到時，再看 depth 1 的子頁面。</li>
 *   <li>每個維度得到 MATCH（比對到選的值）、CONFLICT（沒比對到選的值，但比對到別的值）、UNKNOWN（都沒有，或選「不限」）。</li>
 *   <li>偏好係數：每個維度 MATCH ×{@link ScoreConfig#PREF_MATCH_FACTOR}、CONFLICT ×{@link ScoreConfig#PREF_CONFLICT_FACTOR}、
 *       UNKNOWN ×1，兩個維度相乘，用在排序分數（§6.10）。</li>
 *   <li>prefLevel = #MATCH − #CONFLICT，只用來顯示。treeScore 低於 {@link ScoreConfig#PREF_MIN_SCORE} 時
 *       prefLevel 最多 0、係數最多 1，分數太低的頁面不會因為剛好寫了「台北」就往前排（§6.9）。</li>
 * </ul>
 * 只影響排序，不會刪除結果。要在 treeScore 算完之後呼叫。
 */
public class PreferenceMatcher {

    /** NEARBY：選單一縣市，頁面只寫同區域的其他縣市（例：選台北、頁面寫新北），不加分也不扣分。 */
    public enum State { MATCH, CONFLICT, UNKNOWN, NEARBY }

    /**
     * @param tags 偏好標籤：「台北 ✓」「地區不符」「期別未標示」；選「不限」的維度沒有標籤
     */
    public record Result(int prefLevel, double factor, State region, State period, List<String> tags) {
    }

    private static final DictionaryMatcher REGIONS = new DictionaryMatcher(ScoreConfig.REGION_SYNONYMS, false);
    private static final DictionaryMatcher PERIODS = new DictionaryMatcher(ScoreConfig.PERIOD_SYNONYMS, true);

    /** 比對並把 prefLevel 與偏好係數寫進 tree。 */
    public Result apply(Tree tree, String tavilySnippet, UserPreference pref) {
        Result r = match(tree, tavilySnippet, pref);
        tree.setPrefLevel(r.prefLevel());
        tree.setPrefFactor(r.factor());
        return r;
    }

    public Result match(Tree tree, String tavilySnippet, UserPreference pref) {
        if (pref == null || !pref.isSet()) return new Result(0, 1.0, State.UNKNOWN, State.UNKNOWN, List.of());

        String rootText = TextNormalizer.normalize(text(tree.getRoot()) + "\n" + (tavilySnippet == null ? "" : tavilySnippet));
        StringBuilder children = new StringBuilder();
        for (Node c : tree.getRoot().getChildren()) {
            if (c.isFetched()) children.append(text(c)).append('\n');
        }
        String childText = TextNormalizer.normalize(children.toString());

        RegionHit regionHit = pref.region() == Region.ANY ? new RegionHit(State.UNKNOWN, null)
                : regionState(rootText, childText, pref.region());
        State region = regionHit.state();
        State period = pref.period() == Period.ANY ? State.UNKNOWN
                : state(PERIODS, rootText, childText, pref.period().label());

        int level = count(region, period, State.MATCH) - count(region, period, State.CONFLICT);
        double factor = factor(region) * factor(period);
        if (tree.getScore() < ScoreConfig.PREF_MIN_SCORE) {
            level = Math.min(level, 0);
            factor = Math.min(factor, 1.0);
        }

        List<String> tags = new ArrayList<>();
        if (pref.region() != Region.ANY) tags.add(regionTag(regionHit));
        if (pref.period() != Period.ANY) tags.add(tag(period, pref.period().label(), "期別"));
        return new Result(level, factor, region, period, tags);
    }

    private static double factor(State s) {
        return switch (s) {
            case MATCH -> ScoreConfig.PREF_MATCH_FACTOR;
            case CONFLICT -> ScoreConfig.PREF_CONFLICT_FACTOR;
            case UNKNOWN, NEARBY -> 1.0;
        };
    }

    /** @param city 符合時是比對到的縣市，鄰近時是同區域的縣市，其他情況是 null */
    private record RegionHit(State state, String city) {
    }

    /**
     * 地區：選區域時，區域內任何縣市都算 MATCH；選縣市時，只寫同區域其他縣市是 NEARBY；
     * 只寫範圍外的地方是 CONFLICT。root 有比對到任何地區就用 root，沒有才看 depth 1 子頁面。
     */
    private static RegionHit regionState(String rootText, String childText, Region chosen) {
        Set<String> found = new LinkedHashSet<>(REGIONS.find(rootText));
        if (found.isEmpty()) found.addAll(REGIONS.find(childText));
        if (found.isEmpty()) return new RegionHit(State.UNKNOWN, null);
        Set<String> targets = chosen.isGroup() ? labels(chosen.members()) : Set.of(chosen.label());
        for (String f : found) {
            if (targets.contains(f)) return new RegionHit(State.MATCH, f);
        }
        Region group = chosen.group();
        if (group != null) {
            Set<String> near = labels(group.members());
            for (String f : found) {
                if (near.contains(f)) return new RegionHit(State.NEARBY, f);
            }
        }
        return new RegionHit(State.CONFLICT, null);
    }

    private static Set<String> labels(List<Region> regions) {
        Set<String> s = new LinkedHashSet<>();
        for (Region r : regions) s.add(r.label());
        return s;
    }

    private static String regionTag(RegionHit h) {
        return switch (h.state()) {
            case MATCH -> h.city() + " ✓";
            case NEARBY -> "鄰近：" + h.city();
            case CONFLICT -> "地區不符";
            case UNKNOWN -> "地區未標示";
        };
    }

    /** root 裡有比對到這個維度的任何值就用 root 的結果；完全沒有時才看 depth 1 子頁面。 */
    private static State state(DictionaryMatcher matcher, String rootText, String childText, String chosen) {
        Set<String> found = new LinkedHashSet<>(matcher.find(rootText));
        if (found.isEmpty()) found.addAll(matcher.find(childText));
        if (found.contains(chosen)) return State.MATCH;
        return found.isEmpty() ? State.UNKNOWN : State.CONFLICT;
    }

    private static String tag(State s, String label, String dimension) {
        return switch (s) {
            case MATCH -> label + " ✓";
            case CONFLICT -> dimension + "不符";
            case UNKNOWN, NEARBY -> dimension + "未標示";
        };
    }

    private static int count(State a, State b, State target) {
        return (a == target ? 1 : 0) + (b == target ? 1 : 0);
    }

    private static String text(Node n) {
        return n.getTitle() + "\n" + n.getHeadText() + "\n" + n.getBodyText();
    }
}
