package com.example.search.model;

import java.util.List;

/**
 * Stage 3 一筆搜尋結果（一棵樹），即 §8.2 的 TreeDTO。
 *
 * @param rank        本系統的名次
 * @param domain      來源網域（去掉 www.）
 * @param lang        root 的語言："zh" 或 "en"
 * @param rankScore   §6.10 排序分數 = (baseScore + nameBonus) × rankFactor（負分時改用除的）
 * @param rankFactor  查詢相關度係數 × 偏好係數
 * @param baseScore   加分前的分數：等於 treeScore，但官方網站的負分當 0（§6.13）
 * @param nameBonus   §6.13 名稱查詢的官網／徵才頁加分，乘係數前加上；0 表示沒有
 * @param tavilyRank  Tavily 原始名次：round 0 是合併多個查詢、去重後的順序（§5.3）；
 *                    round 1 是在該相關詞查詢中的名次
 * @param queryLevel  §6.11 查詢相關度：3 = 點進去的頁面有職缺行，2 = 只有子頁有，1 = 只是提到，0 = 沒有
 * @param queryTag    查詢相關度的標籤，例如「有「行銷」實習」
 * @param unverified  root 讀不到、改用 Tavily 內容判斷（排序時再乘 UNVERIFIED_FACTOR）
 * @param expiredYear §6.12 標題年份早於今年時是那個年份（可能已過期，排序時再乘 EXPIRED_FACTOR）；0 表示沒有
 * @param expiredNote §6.12 內文看起來已不收人的原因（「停止招募」「2026/05/08 截止」，同樣乘 EXPIRED_FACTOR）；null 表示沒有
 * @param nonTaiwan   §6.12 標題或網域看起來不是台灣的實習（排序時再乘 NON_TAIWAN_FACTOR）
 * @param reposts     §6.12 同一則公告的其他網址（重複轉貼，已從結果清單移除）
 * @param prefLevel   §6.8 偏好符合程度（−2～2）
 * @param prefTags    偏好標籤，例如「台北 ✓」「期別未標示」
 * @param round       §4.4 延伸輪次：0 是原始查詢，1 是「自動延伸一輪」找到的
 * @param roundTerm   round 1 的結果來自哪個相關詞；round 0 是 null
 * @param snippet     Tavily 摘要
 * @param pages       樹上成功讀到的頁數（root 改用 Tavily 內容時不算）
 * @param failedPages 樹上讀取失敗的頁數
 */
public record TreeResult(int rank, String url, String title, String domain, String lang, double treeScore,
                         double rankScore, double rankFactor, double baseScore, double nameBonus, int tavilyRank, int queryLevel, String queryTag, boolean unverified,
                         int expiredYear, String expiredNote, boolean nonTaiwan, List<String> reposts, int prefLevel, List<String> prefTags, int round, String roundTerm, String snippet,
                         int pages, int failedPages, NodeResult root) {
}
