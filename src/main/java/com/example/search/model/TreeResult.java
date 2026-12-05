package com.example.search.model;

import java.util.List;

/**
 * Stage 3 一筆搜尋結果（一棵樹），即 §8.2 的 TreeDTO。
 *
 * @param rank        本系統的名次
 * @param domain      來源網域（去掉 www.）
 * @param lang        root 的語言："zh" 或 "en"
 * @param tavilyRank  Tavily 原始名次：round 0 是合併多個查詢、去重後的順序（§5.3）；
 *                    round 1 是在該相關詞查詢中的名次
 * @param queryLevel  §6.11 查詢相關度：2 = 查詢詞在標題或 h1～h3，1 = 只在內文或子頁，0 = 沒有
 * @param queryTag    查詢相關度的標籤，例如「標題含「行銷」」
 * @param prefLevel   §6.8 偏好符合程度（−2～2）
 * @param prefTags    偏好標籤，例如「台北 ✓」「期別未標示」
 * @param round       §4.4 延伸輪次：0 是原始查詢，1 是「自動延伸一輪」找到的
 * @param roundTerm   round 1 的結果來自哪個相關詞；round 0 是 null
 * @param snippet     Tavily 摘要
 * @param pages       樹上成功讀到的頁數（root 改用 Tavily 內容時不算）
 * @param failedPages 樹上讀取失敗的頁數
 */
public record TreeResult(int rank, String url, String title, String domain, String lang, double treeScore,
                         int tavilyRank, int queryLevel, String queryTag, int prefLevel, List<String> prefTags, int round, String roundTerm, String snippet,
                         int pages, int failedPages, NodeResult root) {
}
