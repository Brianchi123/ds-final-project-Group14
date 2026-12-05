package com.example.search.core;

import com.example.search.core.Keyword;
import com.example.search.core.ScoreConfig;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * §6.1、§6.2 關鍵字計數。
 * <ul>
 *   <li>中文用子字串比對；英文用字邊界比對（{@code intern} 不會比對到 {@code internal}）。</li>
 *   <li>長詞優先：關鍵字由長到短比對，被長詞用掉的字元位置以 {@code boolean[] used} 標記，短詞不再重複計算。</li>
 * </ul>
 * 輸入文字必須先經過 {@link TextNormalizer#normalize(String)}。
 */
public final class KeywordCounter {

    public static final KeywordCounter DEFAULT = new KeywordCounter(ScoreConfig.KEYWORDS);

    private final List<Keyword> ordered;
    private final Map<Keyword, Pattern> patterns = new HashMap<>();

    public KeywordCounter(List<Keyword> keywords) {
        this.ordered = new ArrayList<>(keywords);
        this.ordered.sort(Comparator.comparingInt((Keyword k) -> k.term().length()).reversed());
        for (Keyword k : keywords) {
            patterns.put(k, compile(k));
        }
    }

    private static Pattern compile(Keyword k) {
        String term = TextNormalizer.normalize(k.term());
        if (k.isChinese()) {
            return Pattern.compile(Pattern.quote(term));
        }
        // 英文：片語中的空白允許任意空白；前後不能緊鄰英數字。
        // 不用 \b，因為 Java 對 \b 與中文字的邊界判定在不同版本不一致。
        String[] words = term.split(" ");
        StringBuilder sb = new StringBuilder("(?<![a-z0-9])");
        for (int i = 0; i < words.length; i++) {
            if (i > 0) sb.append("\\s+");
            sb.append(Pattern.quote(words[i]));
        }
        sb.append("(?![a-z0-9])");
        return Pattern.compile(sb.toString());
    }

    /** 回傳出現次數大於 0 的關鍵字與次數。 */
    public Map<Keyword, Integer> count(String normalizedText) {
        Map<Keyword, Integer> result = new HashMap<>();
        if (normalizedText == null || normalizedText.isEmpty()) return result;

        boolean[] used = new boolean[normalizedText.length()];
        for (Keyword k : ordered) {
            Matcher m = patterns.get(k).matcher(normalizedText);
            int c = 0;
            while (m.find()) {
                if (anyUsed(used, m.start(), m.end())) continue;
                for (int i = m.start(); i < m.end(); i++) used[i] = true;
                c++;
            }
            if (c > 0) result.put(k, c);
        }
        return result;
    }

    private static boolean anyUsed(boolean[] used, int from, int to) {
        for (int i = from; i < to; i++) {
            if (used[i]) return true;
        }
        return false;
    }
}
