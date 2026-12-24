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

    @Test
    void dateBeforeTheDeadlineWord() {
        LocalDate today = LocalDate.of(2026, 12, 24);
        assertEquals("2026/12/23 截止", ExpiryDetector.closedNote("【實習】台灣高鐵116年全年實習方案招募(2026/12/23收件截止)", today));
        assertNull(ExpiryDetector.closedNote("【實習】台灣高鐵116年全年實習方案招募(2026/12/24收件截止)", today));   // 當天還能報名
        assertEquals("2026/03/01 截止", ExpiryDetector.closedNote("長榮航空公司地勤人員招募中(115年3月1日截止)", today));
        assertEquals("2026/06/15 截止", ExpiryDetector.closedNote("即日起至 2026年6月15日(一)下午五點截止", today));
        assertNull(ExpiryDetector.closedNote("實習至 2026年8月31日止", today));               // 實習期間
        assertNull(ExpiryDetector.closedNote("2026/11/01 截止日期：12月30日", today));        // 前面是公告日
        assertNull(ExpiryDetector.closedNote("115年11月1日截止 ｜ 第二梯 116年1月20日截止", today));
    }

    @Test
    void futureInternshipPeriodDoesNotMeanStillOpen() {
        assertEquals("2026/11/23 截止", ExpiryDetector.closedNote(
                "實習期間:2027/02/15 - 2027/08/31\n履歷預計投遞截止日:2026/11/23 12:00", TODAY));
        assertNull(ExpiryDetector.closedNote("第一梯截止 2026/11/23\n第二梯報名期間：2026/12/01～2027/01/15", TODAY));
    }

    @Test
    void applyRangeUsesItsEnd() {
        assertEquals("2026/10/25 截止", ExpiryDetector.closedNote("報名時間2026/09/28~2026/10/25", TODAY));
        assertEquals("2026/10/25 截止", ExpiryDetector.closedNote("報名時間：\n2026年9月28日 - 2026年10月25日", TODAY));
        assertNull(ExpiryDetector.closedNote("報名時間：2026/12/01(二)~12/31(四)", TODAY));
        assertNull(ExpiryDetector.closedNote("報名時間：2026/12/20~1/10", TODAY));
    }

    @Test
    void publishDateOnTheNextLineIsNotADeadline() {
        assertNull(ExpiryDetector.closedNote("2027 實習計畫，歡迎報名!\n2026-12-20 管理員", TODAY));
        assertNull(ExpiryDetector.closedNote("第1梯次報名簡章及計畫簡介\n日期 : 2026-11-11", TODAY));
    }

    @Test
    void rocDeadlineAndOpenEndedStart() {
        assertNull(ExpiryDetector.closedNote("【實習招募】2027台積電學年實習，歡迎報名!\n2026-11-16 報名截止日期:116年1月31日(日)", TODAY));
        assertEquals("2026/10/23 截止", ExpiryDetector.closedNote("報名截止時間 有意申請者請於 115年10月23日(星期五)前", TODAY));
        assertEquals("2026/04/20 截止", ExpiryDetector.closedNote("【報名時間】 即日起至2026/4/20", TODAY));
        assertNull(ExpiryDetector.closedNote("更新日期 115-12-01", TODAY));
    }

    @Test
    void oldAnnouncementWithoutDeadlineIsExpired() {
        assertEquals("2022/02/16 公告", ExpiryDetector.closedNote("暑期實習招募中，歡迎報名!\n2022-02-16", TODAY));
        assertNull(ExpiryDetector.closedNote("寒假實習招募中，歡迎報名!\n2026-10-20", TODAY));
    }

    @Test
    void longDateRangeIsTheInternshipItself() {
        assertEquals("2026/12/23 截止", ExpiryDetector.closedNote("高鐵全年實習方案招募(2026/12/23收件截止)\n"
                + "期間:116 年 7 月 1 日~117 年 8 月 31 日,共 14 個月。 (請有意申請者一併考量)", LocalDate.of(2026, 12, 24)));
    }
}
