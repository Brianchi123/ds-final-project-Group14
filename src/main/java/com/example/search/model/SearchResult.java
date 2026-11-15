package com.example.search.model;

/**
 * 一筆搜尋結果：標題、網址、摘要。
 */
public class SearchResult {

    private final String title;
    private final String url;
    private final String content;

    public SearchResult(String title, String url, String content) {
        this.title = title;
        this.url = url;
        this.content = content;
    }

    public String getTitle() {
        return title;
    }

    public String getUrl() {
        return url;
    }

    public String getContent() {
        return content;
    }
}
