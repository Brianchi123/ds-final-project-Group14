package com.example.search.model;

/**
 * Tavily 回傳的一筆搜尋結果（§5.2）。
 *
 * @param title      標題
 * @param url        網址
 * @param content    Tavily 摘要
 * @param rawContent 整頁純文字（include_raw_content = "text"）；沒有時是空字串
 * @param score      Tavily 的相關度分數，只用來記錄，**不參與我們的排序**
 * @param tavilyRank Tavily 原始名次（從 1 開始）。單一查詢時是在該查詢中的名次；
 *                   SearchCommand 合併多個查詢後，改成合併清單中的名次（§5.3）；0 表示不是 Tavily 找到的（§5.4 實習站）
 */
public record SearchResult(String title, String url, String content, String rawContent, double score,
                           int tavilyRank) {

    public SearchResult {
        title = title == null ? "" : title;
        url = url == null ? "" : url;
        content = content == null ? "" : content;
        rawContent = rawContent == null ? "" : rawContent;
    }

    public SearchResult withTavilyRank(int rank) {
        return new SearchResult(title, url, content, rawContent, score, rank);
    }
}
