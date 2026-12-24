package com.example.search.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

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

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

    @Test
    void closedWordsMeanExpired() {
        assertEquals("停止招募", ExpiryDetector.closedNote("實習 台灣 臺北市 最近更新於 2026-05-07 停止招募 已收藏", TODAY));
        assertEquals("停止招募", ExpiryDetector.closedNote("2026-09-30 截止 本職缺已停止招募，職缺資訊僅供參考", TODAY));
    }

    @Test
    void pastDeadlineMeansExpired() {
        // 九典、TDRI（英文日期）、凱基（校內收件）
        assertEquals("2026/05/08 截止", ExpiryDetector.closedNote("2026-04-20 發布 // 收件截止日期 // 2026/05/08 實習內容", TODAY));
        assertEquals("2026/04/15 截止",
                ExpiryDetector.closedNote("Application Deadline: Until April 15, 2026 (Wednesday)", TODAY));
        assertEquals("2026/10/28 截止", ExpiryDetector.closedNote("2027年實習計畫（校內收件截止日2026年10月28日）", TODAY));
        assertEquals("2026/04/15 截止", ExpiryDetector.closedNote("Deadline: 15 April 2026", TODAY));
    }

    @Test
    void pastInternshipEndDateMeansExpired() {
        LocalDate today = LocalDate.of(2026, 12, 24);
        assertEquals("2026/09/30 實習結束", ExpiryDetector.closedNote("實習結束時間：\n115-09-30\n更新日期 115-12-24", today));
        assertNull(ExpiryDetector.closedNote("實習結束時間： 115-12-31", today));
        assertNull(ExpiryDetector.closedNote("實習結束時間：\n其他條件： 設計類群", today));   // 沒填
    }

    @Test
    void futureOrMissingDeadlineIsNotExpired() {
        // 中租 2027 企金業務實習：申請截止 2026/12/31
        assertNull(ExpiryDetector.closedNote("申請截止：2026年12月31日（四） 投遞履歷", TODAY));
        // 報名期間的開始日已過，但結束日在今天以後
        assertNull(ExpiryDetector.closedNote("報名時間：2026/12/01～2027/01/15", TODAY));
        // 截止日沒有年份、或日期不在截止詞附近
        assertNull(ExpiryDetector.closedNote("報名截止 11/19 日中午 12:00", TODAY));
        assertNull(ExpiryDetector.closedNote("本公司成立於 2010/01/01，歡迎實習生加入", TODAY));
        // 頁面上還有今天以後的日期（公告列表：舊的截止了、新的還在收）
        assertNull(ExpiryDetector.closedNote("A 公司 截止 2026/03/01 ｜ B 公司實習 2027/01/20 開始收件", TODAY));
        assertNull(ExpiryDetector.closedNote("", TODAY));
        assertNull(ExpiryDetector.closedNote(null, TODAY));
        // 不合法的日期不算
        assertNull(ExpiryDetector.closedNote("截止 2026/13/45", TODAY));
    }

    @Test
    void oldNewsPageUsesTheDateInItsUrl() {
        String title = "友達光電推出「A+ 種子計劃」 暑期光電實習專案";
        assertEquals(2004, ExpiryDetector.expiredYear(title, "https://www.auo.com/zh-TW/News_Archive/detail/news_other_20040601", 2026));
        assertEquals(2019, ExpiryDetector.expiredYear(title, "https://a.com/newsroom/press-releases/2019/2019-03-05.html", 2026));
        assertEquals(2020, ExpiryDetector.expiredYear(title, "https://www.ctee.com.tw/news/20200504700357-430503", 2026));
        // 標題的年份優先；文章編號、新聞區以外的網址、今年的新聞不算
        assertEquals(0, ExpiryDetector.expiredYear("2026 暑期實習", "https://a.com/news/20190305", 2026));
        assertEquals(0, ExpiryDetector.expiredYear(title, "https://cd.nccu.edu.tw/news/view/2015", 2026));
        assertEquals(0, ExpiryDetector.expiredYear(title, "https://a.com/files/20190305.pdf", 2026));
        assertEquals(0, ExpiryDetector.expiredYear(title, "https://a.com/news/20260305", 2026));
    }
}
