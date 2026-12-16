package com.example.search.service;

import com.example.search.core.ScoreConfig;
import com.example.search.core.TextNormalizer;
import com.example.search.core.Tree;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * §6.12 重複轉貼：同一則公告被好幾個網站刊登時（例如 nycu.edu.tw 和 osa.nycu.edu.tw），只留排名最前面的一筆，
 * 其他的收在它底下。判斷方式：
 * <ol>
 *   <li>標題相同：標題依「|」「 - 」切開後取最長的一段（去掉網站名稱），只留文字和數字，
 *       至少 {@link ScoreConfig#DUPLICATE_MIN_TITLE_CHARS} 個字（太短的標題像「Instagram」「實習資訊」，不同網頁也會一樣）。</li>
 *   <li>內文也相近：root 內文的字元 bigram Jaccard 相似度至少 {@link ScoreConfig#DUPLICATE_BODY_SIMILARITY}
 *       （同一系所網站上標題相同的不同頁面不會被合併）。</li>
 * </ol>
 */
public final class DuplicateFolder {

    private DuplicateFolder() {
    }

    /** 一組重複的結果：第一筆是保留的，其餘是轉貼。 */
    public record Group(Tree kept, List<Tree> reposts) {
    }

    /** ranked 要先排好序；回傳的順序和 ranked 一樣，每組以排名最前面的為代表。 */
    public static List<Group> fold(List<Tree> ranked) {
        List<Group> groups = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        List<Set<String>> grams = new ArrayList<>();
        for (Tree t : ranked) {
            String key = titleKey(t.getRoot().getTitle());
            Set<String> g = null;
            int found = -1;
            if (key != null) {
                g = bigrams(t.getRoot().getBodyText());
                for (int i = 0; i < groups.size() && found < 0; i++) {
                    if (key.equals(keys.get(i)) && similarity(g, grams.get(i)) >= ScoreConfig.DUPLICATE_BODY_SIMILARITY) {
                        found = i;
                    }
                }
            }
            if (found >= 0) {
                groups.get(found).reposts().add(t);
            } else {
                groups.add(new Group(t, new ArrayList<>()));
                keys.add(key);
                grams.add(g);
            }
        }
        return groups;
    }

    /** 標題去掉網站名稱、只留文字和數字；太短時是 null（不參與合併）。 */
    static String titleKey(String title) {
        if (title == null) return null;
        String best = "";
        for (String seg : QueryRelevance.TITLE_SEPARATOR.split(TextNormalizer.normalize(title))) {
            String s = seg.replaceAll("[^\\p{L}\\p{N}]", "");
            if (s.length() > best.length()) best = s;
        }
        return best.codePointCount(0, best.length()) >= ScoreConfig.DUPLICATE_MIN_TITLE_CHARS ? best : null;
    }

    static double similarity(Set<String> a, Set<String> b) {
        if (a == null || b == null) return 0;
        if (a.isEmpty() && b.isEmpty()) return 1;
        Set<String> inter = new HashSet<>(a);
        inter.retainAll(b);
        return (double) inter.size() / (a.size() + b.size() - inter.size());
    }

    static Set<String> bigrams(String text) {
        String s = TextNormalizer.normalize(text == null ? "" : text).replaceAll("[^\\p{L}\\p{N}]", "");
        Set<String> out = new HashSet<>();
        for (int i = 0; i + 2 <= s.length(); i++) out.add(s.substring(i, i + 2));
        return out;
    }
}
