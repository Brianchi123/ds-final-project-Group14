package com.example.search.service;

import com.example.search.core.LanguageDetector;
import com.example.search.model.Period;
import com.example.search.model.Region;
import com.example.search.model.SearchRequest;
import com.example.search.model.UserPreference;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

/**
 * §5.1 查詢擴展：一次輸入產生 2～4 個 Tavily 查詢。
 * <pre>
 *   Q1 一律                          {中文詞} 實習
 *   Q2 一律                          {中文詞} 實習生 招募
 *   Q3 英文輸入，或中文在字典裡查得到  {英文詞} internship Taiwan
 *   Q4 有設定任一偏好                {中文詞} {暑期實習|學期實習|實習} {地區}
 * </pre>
 * 英文輸入時，{中文詞} 是字典查到的中文；查不到時 Q1、Q2 改用英文
 * （{@code xxx internship Taiwan}、{@code xxx intern hiring Taiwan}），Q4 用原本的輸入。
 * 重複的查詢只送一次。
 */
public class QueryExpander {

    /** 用 {@link SearchRequest#searchQuery()}（點選相關詞時是「原始輸入 相關詞」）擴展。 */
    public List<String> expand(SearchRequest request) {
        return expand(request.searchQuery(), request.preference());
    }

    public List<String> expand(String q, UserPreference pref) {
        String zh;      // 用在中文查詢（Q1、Q2、Q4）的詞；null 表示 Q1、Q2 要用英文
        String en;      // 用在 Q3 的英文詞；null 表示沒有 Q3
        if (LanguageDetector.containsHan(q)) {
            zh = q;
            en = FieldDictionary.toEnglish(q).orElse(null);
        } else {
            Optional<String> found = FieldDictionary.toChinese(q);
            zh = found.orElse(null);
            en = q;
        }

        LinkedHashSet<String> queries = new LinkedHashSet<>();
        if (zh != null) {
            queries.add(zh + " 實習");
            queries.add(zh + " 實習生 招募");
        } else {
            queries.add(q + " internship Taiwan");
            queries.add(q + " intern hiring Taiwan");
        }
        if (en != null) queries.add(en + " internship Taiwan");

        if (pref.isSet()) {
            List<String> parts = new ArrayList<>();
            parts.add(zh != null ? zh : q);
            parts.add(periodWord(pref.period()));
            if (pref.region() != Region.ANY) parts.add(pref.region().queryTerm());
            queries.add(String.join(" ", parts));
        }
        return List.copyOf(queries);
    }

    /** Q4 的期別詞。 */
    private static String periodWord(Period p) {
        return switch (p) {
            case SUMMER -> "暑期實習";
            case SEMESTER -> "學期實習";
            case ANY -> "實習";
        };
    }
}
