package com.example.search.model;

import com.example.search.core.ScoreConfig;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Stage 1 單一頁面的排名結果。
 *
 * @param score       排序用分數 = nodeScore + domainBonus
 * @param nodeScore   §6.5 關鍵字分數（已扣年資分）
 * @param domainBonus §6.6 網域加分
 * @param expCount    年資要求句數
 * @param keywords    出現過的關鍵字（依關鍵字表順序）
 */
public record PageRankResult(int rank, String url, String title, double score, double nodeScore,
                             double domainBonus, int expCount, boolean fetched, String error,
                             List<KeywordStat> keywords) {

    /** 年資扣分總數（expCount × EXP_PENALTY），給前端顯示用，前端不必知道每句扣幾分。 */
    @JsonProperty("expPenalty")
    public double expPenalty() {
        return expCount * ScoreConfig.EXP_PENALTY;
    }
}
