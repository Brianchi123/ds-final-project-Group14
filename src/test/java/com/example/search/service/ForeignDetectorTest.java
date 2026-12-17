package com.example.search.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** §6.12 可能不在台灣的實習。標題都來自 2026-12-17 評估資料。 */
class ForeignDetectorTest {

    @Test
    void simplifiedChineseTitle() {
        assertTrue(ForeignDetector.isNonTaiwan("极客优 正在招聘 python实习生 -实习僧", "https://wap.shixiseng.com/a"));
        assertTrue(ForeignDetector.isNonTaiwan("拼吧校圈日常实习 - 超级简历WonderCV", "https://www.wondercv.com/a"));
    }

    @Test
    void foreignPlaceInTitle() {
        assertTrue(ForeignDetector.isNonTaiwan("2026年暑假北京網信企業實習活動 on Instagram", "https://www.instagram.com/p/x"));
        assertTrue(ForeignDetector.isNonTaiwan("Data Analyst Intern - Hong Kong", "https://example.com"));
    }

    @Test
    void foreignHost() {
        assertTrue(ForeignDetector.isNonTaiwan("公務員事務局局長勉勵政務職系暑期實習生（附圖）", "https://www.info.gov.hk/gia/1.htm"));
        assertTrue(ForeignDetector.isNonTaiwan("人民網青海頻道招2025年暑期實習生啦！", "http://qh.people.com.cn/n2/1.html"));
    }

    @Test
    void companiesRegisteredInTaiwanAreNotForeign() {
        // 「香港商」「新加坡商」「上海商銀」是在台灣登記的公司
        assertFalse(ForeignDetector.isNonTaiwan("香港商蘋果亞洲 行銷實習生", "https://www.104.com.tw/job/1"));
        assertFalse(ForeignDetector.isNonTaiwan("新加坡商蝦皮娛樂電商 行銷實習", "https://www.104.com.tw/job/2"));
        assertFalse(ForeignDetector.isNonTaiwan("上海商業儲蓄銀行 儲備幹部實習", "https://www.scsb.com.tw/"));
    }

    @Test
    void taiwanWordOverrides() {
        assertFalse(ForeignDetector.isNonTaiwan("Taiwan & Quantum Frontiers: Yi Hong's Unforgettable Internship",
                "https://www.nyp.edu.sg/a"));
    }

    @Test
    void ordinaryTaiwanPage() {
        assertFalse(ForeignDetector.isNonTaiwan("【學生實習/工讀】QA(Python)實習生 - 華碩雲端", "https://www.chickpt.com.tw/job-1"));
        assertFalse(ForeignDetector.isNonTaiwan("Shanghaiese food intern", "https://example.com"));   // 英文要有字邊界
        assertFalse(ForeignDetector.isNonTaiwan(null, null));
    }
}
