package com.example.search.model;

/**
 * Stage 2 一個網站（一棵樹）的排名結果。
 *
 * @param pages       樹上成功讀到的頁數（含 root）
 * @param failedPages 樹上讀取失敗的頁數
 */
public record SiteRankResult(int rank, String url, String title, double treeScore, boolean fetched,
                             String error, int pages, int failedPages, NodeResult root) {
}
