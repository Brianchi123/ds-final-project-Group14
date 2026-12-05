package com.example.search.model;

import com.example.search.core.ScoreConfig;

/**
 * 一次搜尋的輸入（§4.3 F1、F2，§4.4）。
 *
 * @param query       使用者原始輸入（去掉前後空白），1～{@link ScoreConfig#QUERY_MAX_LENGTH} 字；
 *                    查詢相關度（§6.11）一律以它為準
 * @param expand      「自動延伸一輪」（§4.4）
 * @param relatedTerm 點選的相關詞（§4.4 手動重搜）；null 表示一般搜尋。有值時以「原始輸入 + 相關詞」查詢
 */
public record SearchRequest(String query, UserPreference preference, boolean expand, String relatedTerm) {

    public SearchRequest {
        query = query == null ? "" : query.strip();
        if (query.isEmpty()) throw new IllegalArgumentException("請輸入領域或技能");
        checkLength(query, "查詢");
        if (preference == null) preference = UserPreference.NONE;
        if (relatedTerm != null) {
            relatedTerm = relatedTerm.strip();
            if (relatedTerm.isEmpty()) relatedTerm = null;
            else checkLength(relatedTerm, "相關詞");
        }
    }

    public SearchRequest(String query, UserPreference preference, boolean expand) {
        this(query, preference, expand, null);
    }

    public static SearchRequest of(String query) {
        return new SearchRequest(query, UserPreference.NONE, false, null);
    }

    /** 實際拿去擴展、送給 Tavily 的查詢：一般搜尋是原始輸入，點選相關詞時是「原始輸入 相關詞」。 */
    public String searchQuery() {
        return relatedTerm == null ? query : query + " " + relatedTerm;
    }

    private static void checkLength(String s, String name) {
        if (s.codePointCount(0, s.length()) > ScoreConfig.QUERY_MAX_LENGTH) {
            throw new IllegalArgumentException(name + "最多 " + ScoreConfig.QUERY_MAX_LENGTH + " 個字");
        }
    }
}
