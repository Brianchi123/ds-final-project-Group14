package com.example.search.model;

import java.util.List;

/** Stage 1 的完整輸出（out/stage1.json 與 /api/stage1 共用）。 */
public record Stage1Report(String generatedAt, String urlFile, long elapsedMs, List<PageRankResult> results) {
}
