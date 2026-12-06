package com.example.search.model;

import com.example.search.core.ScoreConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PageRankResultTest {

    @Test
    void jsonIncludesExpPenaltyFromScoreConfig() throws Exception {
        PageRankResult r = new PageRankResult(1, "https://a.example", "A", 10, 10, 0, 3, true, null, List.of());
        JsonNode json = new ObjectMapper().valueToTree(r);
        // 前端不寫死每句扣幾分，直接顯示 API 回傳的扣分總數
        assertEquals(3 * ScoreConfig.EXP_PENALTY, json.get("expPenalty").asDouble());
        assertEquals(3, json.get("expCount").asInt());
    }
}
