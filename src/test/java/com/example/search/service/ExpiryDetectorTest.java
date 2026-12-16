package com.example.search.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExpiryDetectorTest {

    @Test
    void westernYear() {
        assertEquals(2025, ExpiryDetector.expiredYear("台灣設計研究院 - 2025年暑期實習生 - 互動設計系", 2026));
        assertEquals(0, ExpiryDetector.expiredYear("台灣設計研究院2026年暑期實習生招募計畫開跑！", 2026));
        assertEquals(0, ExpiryDetector.expiredYear("Software Engineering Intern, Summer 2027", 2026));
    }

    @Test
    void largestYearWins() {
        assertEquals(2027, ExpiryDetector.latestYear("2026 外商實習 45｜NVIDIA 2027 實習在收"));
        assertEquals(0, ExpiryDetector.expiredYear("2026 外商實習 45｜NVIDIA 2027 實習在收", 2026));
    }

    @Test
    void rocYear() {
        assertEquals(2022, ExpiryDetector.expiredYear("【111年實習】行政院環境保護署", 2026));
        assertEquals(2024, ExpiryDetector.latestYear("113年度暑期實習"));
        // 114 學年是 2025 年 8 月到 2026 年 7 月，算到 2026
        assertEquals(2026, ExpiryDetector.latestYear("114學年資料科學實習計畫說明會"));
        assertEquals(0, ExpiryDetector.expiredYear("114學年資料科學實習計畫說明會", 2026));
    }

    @Test
    void noYearOrOtherNumbers() {
        assertEquals(0, ExpiryDetector.latestYear("行銷實習生"));
        assertEquals(0, ExpiryDetector.latestYear("Top 2000 Companies Internship"));  // 範圍外
        assertEquals(0, ExpiryDetector.latestYear("月薪 32000 實習"));
        assertEquals(0, ExpiryDetector.latestYear("每週 120 小時"));
        assertEquals(0, ExpiryDetector.latestYear(null));
    }
}
