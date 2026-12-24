package com.example.search.service;

import com.example.search.core.LanguageDetector;
import com.example.search.core.ScoreConfig;
import com.example.search.model.Period;
import com.example.search.model.Region;
import com.example.search.model.SearchRequest;
import com.example.search.model.UserPreference;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * §4.3 讀懂輸入：使用者常直接打「永豐金控 實習」「台北 行銷實習生」「PM 暑期實習」。
 * <ul>
 *   <li>「實習」「職缺」「徵才」這類詞（{@link ScoreConfig#INPUT_INTENT_WORDS}）去掉：我們本來就只找實習，
 *       留著會變成查詢詞，公司名稱也會認不出來。</li>
 *   <li>地區、期別轉成偏好；選單已經選的優先。</li>
 *   <li>去掉後沒有剩下任何詞時（「實習」「台北 實習」），查詢照原樣。</li>
 * </ul>
 */
public final class InputParser {

    private InputParser() {
    }

    public static SearchRequest parse(SearchRequest request) {
        Region region = request.preference().region();
        Period period = request.preference().period();
        List<String> kept = new ArrayList<>();
        for (String raw : request.query().split("\\s+")) {
            Period p = periodOf(raw);
            if (p != Period.ANY) {
                if (period == Period.ANY) period = p;
                continue;
            }
            String word = stripIntent(raw);
            if (word.isEmpty()) continue;
            Region r = regionOf(word);
            if (r == Region.ANY) {
                String rest = fieldAfterRegion(word);   // 「台北行銷」；「台中銀行」不拆
                if (!rest.equals(word)) {
                    r = regionOf(word.substring(0, word.length() - rest.length()));
                    kept.add(rest);
                } else {
                    kept.add(word);
                }
            }
            if (region == Region.ANY) region = r;
        }
        if (kept.isEmpty()) return request;
        return new SearchRequest(String.join(" ", kept), new UserPreference(region, period), request.expand(),
                request.relatedTerm());
    }

    /** 去掉整個詞或結尾的「實習生」「職缺」；剩下的不像領域或名稱（「校外實習」「海外實習」）時不去。 */
    private static String stripIntent(String word) {
        String lower = word.toLowerCase(Locale.ROOT);
        if (ScoreConfig.INPUT_INTENT_WORDS.contains(lower)) return "";
        for (String s : ScoreConfig.INPUT_INTENT_WORDS) {
            if (!LanguageDetector.containsHan(s) || !lower.endsWith(s)) continue;
            String head = word.substring(0, word.length() - s.length());
            if (ScoreConfig.INPUT_KEEP_BEFORE_INTENT.contains(head)) return word;
            return stripIntent(head);
        }
        return word;
    }

    private static Region regionOf(String word) {
        for (Map.Entry<String, List<String>> e : ScoreConfig.REGION_SYNONYMS.entrySet()) {
            if (e.getValue().stream().anyMatch(word::equalsIgnoreCase)) return Region.fromParam(e.getKey());
        }
        return ScoreConfig.REGION_GROUPS.containsKey(word) ? Region.fromParam(word) : Region.ANY;
    }

    private static Period periodOf(String word) {
        for (Map.Entry<String, List<String>> e : ScoreConfig.INPUT_PERIOD_WORDS.entrySet()) {
            if (e.getValue().stream().anyMatch(word::equalsIgnoreCase)) return Period.fromParam(e.getKey());
        }
        return Period.ANY;
    }

    /** 開頭是地區、後面是字典裡的領域時回傳領域，否則回傳原本的詞。 */
    private static String fieldAfterRegion(String word) {
        for (int i = word.length() - 1; i >= 2; i--) {
            if (regionOf(word.substring(0, i)) != Region.ANY && FieldDictionary.isField(word.substring(i))) {
                return word.substring(i);
            }
        }
        return word;
    }
}
