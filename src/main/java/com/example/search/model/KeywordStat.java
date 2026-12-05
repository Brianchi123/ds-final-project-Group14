package com.example.search.model;

/** 輸出用：某關鍵字在一頁中的次數與得分。 */
public record KeywordStat(String keyword, String group, double weight, int title, int head, int body, double score) {
}
