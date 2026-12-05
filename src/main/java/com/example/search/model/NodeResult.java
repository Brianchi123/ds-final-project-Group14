package com.example.search.model;

import java.util.List;

/**
 * 輸出用的一個樹節點（§8.2 NodeDTO）。
 *
 * @param domainBonus 網域加分（只有 root 有）
 * @param treeScore   這個節點為 root 的子樹分數（§6.7）
 * @param error       讀取失敗的原因；fallback 不是 null 時，是 root 原本的失敗原因
 * @param fallback    root 讀取失敗、改用 Tavily 內容計分時的來源（例如 "Tavily raw_content"），否則是 null
 * @param keywords    出現過的關鍵字與各位置次數
 * @param children    子節點；讀取失敗的子節點也會列出（fetched = false），但不算進父節點的平均
 */
public record NodeResult(String url, String title, int depth, double nodeScore, double domainBonus,
                         double treeScore, boolean fetched, String error, String fallback, int expCount,
                         List<KeywordStat> keywords, List<NodeResult> children) {
}
