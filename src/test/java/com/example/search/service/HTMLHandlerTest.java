package com.example.search.service;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class HTMLHandlerTest {

    /** 讀 src/test/resources/html/ 的固定檔案；charset 傳 null，讓 Jsoup 依 &lt;meta charset&gt; 判斷，和真正連網時一樣。 */
    static PageContent load(String name) throws IOException {
        try (InputStream in = HTMLHandlerTest.class.getResourceAsStream("/html/" + name)) {
            assertNotNull(in, "找不到測試檔 " + name);
            Document doc = Jsoup.parse(in, null, "https://example.com/" + name);
            return HTMLHandler.extract("https://example.com/" + name, doc);
        }
    }

    @Test
    void decodesBig5ByMetaCharset() throws IOException {
        PageContent p = load("intern-zh-big5.html");
        assertEquals("暑期實習計畫", p.title());
        assertTrue(p.headText().contains("應徵方式"));
        assertTrue(p.bodyText().contains("不限科系"));
        assertNull(HTMLHandler.unusableReason(p), "正常頁面應該可以使用");
    }

    @Test
    void bodyExcludesHeadingsAndScripts() throws IOException {
        PageContent p = load("intern-en.html");
        assertEquals("Intern Program", p.headText());
        assertFalse(p.bodyText().contains("Intern Program"));
        assertFalse(p.bodyText().contains("var intern"));
        assertTrue(p.bodyText().contains("How to apply"));
    }

    @Test
    void bodyKeepsBlockLineBreaks() throws IOException {
        String body = load("intern-en.html").bodyText();
        assertTrue(body.matches("(?s).*Responsibilities\\s*\\n\\s*How to apply.*"), body);
    }

    @Test
    void detectsSoft404() throws IOException {
        assertEquals("找不到頁面（軟 404）", HTMLHandler.unusableReason(load("soft-404.html")));
    }

    @Test
    void detectsJavaScriptShell() throws IOException {
        assertTrue(HTMLHandler.unusableReason(load("js-shell.html")).startsWith("內容過少"));
    }

    @Test
    void detectsBotChallenge() throws IOException {
        assertEquals("被防爬蟲驗證頁擋下", HTMLHandler.unusableReason(load("bot-challenge.html")));
    }

    // ---------------- §7.1 子連結 ----------------

    static PageContent loadAt(String name, String url) throws IOException {
        try (InputStream in = HTMLHandlerTest.class.getResourceAsStream("/html/" + name)) {
            return HTMLHandler.extract(url, Jsoup.parse(in, null, url));
        }
    }

    @Test
    void subLinksFollowSelectionRules() throws IOException {
        PageContent p = loadAt("links.html", "https://www.example.com/");
        List<String> links = HTMLHandler.getSubLinks(p, Set.of("https://www.example.com/visited-page"), 5);
        assertEquals(List.of(
                // 1. 含實習相關詞，同網站，依出現順序（utm 參數去掉後與下一個重複，只留一個）
                "https://www.example.com/jobs/marketing-intern",
                "https://www.example.com/careers/program",
                // 1. 含實習相關詞，但不同網站
                "https://other.example.net/internship",
                // 2. 同網站，依出現順序
                "https://www.example.com/about",
                "https://www.example.com/news/2026"), links);
    }

    @Test
    void subLinksExcludeUnwanted() throws IOException {
        PageContent p = loadAt("links.html", "https://www.example.com/");
        List<String> all = HTMLHandler.getSubLinks(p, Set.of("https://www.example.com/visited-page"), 100);
        for (String bad : List.of("facebook.com", "/login", "signup", "/privacy", ".pdf", ".jpg", "mailto", "tel:",
                "javascript", "visited-page")) {
            assertTrue(all.stream().noneMatch(u -> u.contains(bad)), "不應出現：" + bad + " in " + all);
        }
        assertFalse(all.contains("https://www.example.com"), "不包含這頁自己");
        assertEquals(1, all.stream().filter(u -> u.contains("marketing-intern")).count(), "正規化後重複的只留一個");
        assertTrue(all.contains("https://partner.example.org/blog"), "其他網站的一般連結排在最後，但不排除");
        assertEquals("https://partner.example.org/blog", all.get(all.size() - 1));
    }

    @Test
    void sameSiteIgnoresWwwAndSubdomain() {
        assertTrue(HTMLHandler.sameSite("www.example.com", "example.com"));
        assertTrue(HTMLHandler.sameSite("careers.example.com", "www.example.com"));
        assertFalse(HTMLHandler.sameSite("example.com", "notexample.com"));
    }

    @Test
    void samePathIsCappedSoNavigationDoesNotTakeAllSlots() {
        String html = "<html><head><title>職缺</title></head><body>"
                + "<a href='/jobs/for-it'>IT</a><a href='/jobs/for-design'>設計</a><a href='/jobs/for-hr'>HR</a>"
                + "<a href='/jobs/for-law'>法務</a><a href='/jobs/for-sales'>業務</a>"
                + "<a href='/companies/acme/jobs/marketing-intern'>行銷實習生</a>"
                + "<a href='/companies/acme'>公司介紹</a></body></html>";
        PageContent p = HTMLHandler.extract("https://jobs.example.com/x", Jsoup.parse(html, "https://jobs.example.com/x"));
        List<String> links = HTMLHandler.getSubLinks(p, Set.of(), 5);
        // 先選：同一路徑 /jobs/ 最多 2 個，再來是其他路徑；名額還剩 1 個，才遞補 /jobs/for-hr。回傳時維持原本的排序。
        assertEquals(List.of(
                "https://jobs.example.com/jobs/for-it",
                "https://jobs.example.com/jobs/for-design",
                "https://jobs.example.com/jobs/for-hr",
                "https://jobs.example.com/companies/acme/jobs/marketing-intern",
                "https://jobs.example.com/companies/acme"), links);
        assertFalse(links.contains("https://jobs.example.com/jobs/for-law"));
    }
}
