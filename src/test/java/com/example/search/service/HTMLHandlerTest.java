package com.example.search.service;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;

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
}
