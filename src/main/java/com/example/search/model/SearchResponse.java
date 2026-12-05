package com.example.search.model;

import java.util.List;

/**
 * /api/search 的回傳內容（§8.2）。
 *
 * @param results      排序後的結果
 * @param relatedTerms §4.4 從 round 0 前 10 名擷取的相關詞（最多 8 個）
 */
public record SearchResponse(List<TreeResult> results, List<String> relatedTerms, Meta meta) {

    /**
     * @param queries       round 0 送出的查詢（§5.1）
     * @param expandQueries 「自動延伸一輪」送出的查詢（§4.4）；沒有延伸時是空清單
     * @param failedQueries 失敗、而且沒有快取可用的查詢
     * @param elapsedMs     整次查詢的耗時
     * @param partial       超過時限，有頁面沒讀完（§11）
     * @param candidates    合併、去重後的候選網址數
     */
    public record Meta(List<String> queries, List<String> expandQueries, List<String> failedQueries, long elapsedMs, boolean partial,
                       int candidates, int pagesFetched, int pagesFailed) {
    }
}
