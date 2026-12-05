package com.example.search.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UrlAndDomainTest {

    @Test
    void normalizeRemovesFragmentTrackingAndTrailingSlash() {
        assertEquals(UrlNormalizer.normalize("https://Example.COM/jobs/?id=3&utm_source=fb&fbclid=x#top"),
                UrlNormalizer.normalize("https://example.com/jobs?id=3"));
        assertEquals("https://example.com/jobs?id=3", UrlNormalizer.normalize("https://example.com/jobs?id=3&gclid=1"));
        assertEquals("https://example.com", UrlNormalizer.normalize("HTTPS://EXAMPLE.com/"));
    }

    @Test
    void normalizeDropsRefAndLanguageParams() {
        assertEquals("https://www.cake.me/jobs/for-it", UrlNormalizer.normalize("https://www.cake.me/jobs/for-it?ref=navs_job_search_it"));
        assertEquals("https://www.cake.me/campaigns/internship", UrlNormalizer.normalize("https://www.cake.me/campaigns/internship?locale=ja"));
        assertEquals("https://x.com/job?id=3", UrlNormalizer.normalize("https://x.com/job?lang=en&id=3"), "其他參數保留");
        assertEquals("https://www.appier.com/en/why-appier", UrlNormalizer.normalize("https://www.appier.com/en/why-appier?hsLang=en"));
    }

    @Test
    void normalizeKeepsPathCaseAndChinese() {
        assertEquals("https://example.com/Jobs/實習", UrlNormalizer.normalize("https://example.com/Jobs/實習/"));
    }

    @Test
    void hostExtraction() {
        assertEquals("www.104.com.tw", UrlNormalizer.host("https://www.104.com.tw:443/job/abc?x=1"));
    }

    @Test
    void domainBonus() {
        assertEquals(20, DomainBonus.of("https://careers.example.com/summer-intern"));
        assertEquals(20, DomainBonus.of("https://example.com.tw/recruit"));
        assertEquals(10, DomainBonus.of("https://www.104.com.tw/job/intern"), "求職平台即使網址含 intern 也是 +10");
        assertEquals(10, DomainBonus.of("https://tw.linkedin.com/jobs/view/1"));
        assertEquals(10, DomainBonus.of("https://www.cake.me/jobs"));
        assertEquals(0, DomainBonus.of("https://www.ptt.cc/bbs/Salary/M.1.html"));
        assertEquals(0, DomainBonus.of("https://not104.com.tw/"), "不能只比對字尾字串");
    }
}
