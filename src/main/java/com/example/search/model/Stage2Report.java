package com.example.search.model;

import java.util.List;

/**
 * Stage 2 的完整輸出（out/stage2.json 與 /api/stage2 共用）。
 *
 * @param partial 是否超過時限，有頁面沒讀完
 */
public record Stage2Report(String generatedAt, String urlFile, long elapsedMs, boolean partial,
                           int pagesFetched, int pagesFailed, List<SiteRankResult> results) {
}
