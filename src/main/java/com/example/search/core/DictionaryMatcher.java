package com.example.search.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * §6.8 地區、期別字典比對：找出文字裡出現了哪些「名稱」（例如台北、新北）。
 * <ul>
 *   <li>所有名稱的同義詞一起依長度由長到短比對，長詞用掉的字元位置以 {@code boolean[] used} 標記，
 *       短詞不會再比對到同一段（「新北市」不會再算成「北市」、"new taipei" 不會再算成 "taipei"）。</li>
 *   <li>英文同義詞前後不能緊鄰英數字（同 §6.1 的字邊界）。</li>
 * </ul>
 * 輸入文字必須先經過 {@link TextNormalizer#normalize(String)}。
 */
public final class DictionaryMatcher {

    private record Entry(String label, Pattern pattern, int length) {
    }

    private final List<Entry> entries = new ArrayList<>();

    /**
     * @param synonyms 名稱 → 同義詞
     * @param regex    true 時同義詞是 regex；false 時是字面字串
     */
    public DictionaryMatcher(Map<String, List<String>> synonyms, boolean regex) {
        for (Map.Entry<String, List<String>> e : synonyms.entrySet()) {
            for (String s : e.getValue()) {
                String term = TextNormalizer.normalize(s);
                String body = regex ? term : Pattern.quote(term);
                StringBuilder p = new StringBuilder();
                if (Character.isLetterOrDigit(term.charAt(0)) && term.charAt(0) < 128) p.append("(?<![a-z0-9])");
                p.append(body);
                char last = term.charAt(term.length() - 1);
                if (Character.isLetterOrDigit(last) && last < 128) p.append("(?![a-z0-9])");
                entries.add(new Entry(e.getKey(), Pattern.compile(p.toString()), term.length()));
            }
        }
        entries.sort(Comparator.comparingInt(Entry::length).reversed());
    }

    /** 回傳文字裡出現的名稱（依字典順序）。 */
    public Set<String> find(String normalizedText) {
        Set<String> found = new LinkedHashSet<>();
        if (normalizedText == null || normalizedText.isEmpty()) return found;
        boolean[] used = new boolean[normalizedText.length()];
        for (Entry e : entries) {
            Matcher m = e.pattern().matcher(normalizedText);
            while (m.find()) {
                if (m.start() == m.end() || anyUsed(used, m.start(), m.end())) continue;
                for (int i = m.start(); i < m.end(); i++) used[i] = true;
                found.add(e.label());
            }
        }
        return found;
    }

    private static boolean anyUsed(boolean[] used, int from, int to) {
        for (int i = from; i < to; i++) {
            if (used[i]) return true;
        }
        return false;
    }
}
