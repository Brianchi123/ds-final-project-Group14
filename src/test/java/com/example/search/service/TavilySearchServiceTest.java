package com.example.search.service;

import com.example.search.model.SearchResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 只測解析與快取；金鑰一律留空，不會連到 Tavily。 */
class TavilySearchServiceTest {

    private static String fixture() throws IOException {
        return new String(TavilySearchServiceTest.class.getResourceAsStream("/tavily/marketing.json").readAllBytes(),
                StandardCharsets.UTF_8);
    }

    @Test
    void parsesResultsInOrder() throws IOException {
        List<SearchResult> rs = TavilySearchService.parse(fixture());
        assertEquals(3, rs.size());   // 沒有網址的那筆略過
        SearchResult first = rs.get(0);
        assertEquals("暑期實習生招募｜範例公司", first.title());
        assertEquals("https://careers.example.com/intern", first.url());
        assertEquals(1, first.tavilyRank());
        assertEquals(0.91, first.score(), 1e-9);
        assertTrue(first.rawContent().contains("不限科系"));
        assertEquals("", rs.get(2).rawContent());   // raw_content 是 null
        assertEquals(3, rs.get(2).tavilyRank());
    }

    @Test
    void badJsonGivesEmptyList() {
        assertTrue(TavilySearchService.parse("not json").isEmpty());
    }

    @Test
    void usesCacheWithoutApiKey(@TempDir Path dir) throws Exception {
        TavilySearchService s = new TavilySearchService(true, "", dir.toString());
        assertFalse(s.isReady());
        Path f = dir.resolve(HTMLHandler.sha1(new com.fasterxml.jackson.databind.ObjectMapper()
                .writeValueAsString(TavilySearchService.requestBody("行銷 實習"))) + ".json");
        Files.writeString(f, fixture(), StandardCharsets.UTF_8);
        assertEquals(3, s.search("  行銷 實習 ").size());

        // 過期的快取在 API 無法使用時仍然使用（§11）
        Files.setLastModifiedTime(f, FileTime.fromMillis(System.currentTimeMillis() - 30L * 24 * 3600 * 1000));
        assertEquals(3, s.search("行銷 實習").size());
    }

    @Test
    void throwsWhenNoKeyAndNoCache(@TempDir Path dir) {
        TavilySearchService s = new TavilySearchService(true, "", dir.toString());
        assertThrows(TavilyUnavailableException.class, () -> s.search("行銷 實習"));
    }

    @Test
    void requestBodyFollowsSpec() {
        var body = TavilySearchService.requestBody("行銷 實習");
        assertEquals("basic", body.get("search_depth"));
        assertEquals("taiwan", body.get("country"));
        assertEquals("text", body.get("include_raw_content"));
        assertEquals(10, body.get("max_results"));
        assertEquals(false, body.get("include_answer"));
    }

    @Test
    void includeDomainsOnlyWhenGiven() {
        assertFalse(TavilySearchService.requestBody("行銷 實習").containsKey("include_domains"));
        var body = TavilySearchService.requestBody("行銷 實習", List.of("yourator.co", "cake.me"));
        assertEquals(List.of("yourator.co", "cake.me"), body.get("include_domains"));
    }
}
