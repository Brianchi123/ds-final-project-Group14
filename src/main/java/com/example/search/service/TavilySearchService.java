package com.example.search.service;

import com.example.search.core.ScoreConfig;
import com.example.search.model.SearchResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * §5.2 呼叫 Tavily Search API，並把回傳的 JSON 整理成 SearchResult 清單。
 * <ul>
 *   <li>快取：以「查詢 + 參數」的 SHA-1 為檔名存到 {@code cache/tavily/<hash>.json}，有效期 7 天。</li>
 *   <li>沒設定金鑰、API 錯誤（401/429/5xx、逾時）時，有快取（即使過期）就用快取；沒有就丟出
 *       {@link TavilyUnavailableException}（§11）。</li>
 *   <li>Tavily 的 score 只記錄，不參與排序。</li>
 *   <li>金鑰只放在 Authorization header，不寫進 log、快取或回應。</li>
 * </ul>
 */
@Service
public class TavilySearchService {

    private static final Logger log = LoggerFactory.getLogger(TavilySearchService.class);
    private static final String TAVILY_URL = "https://api.tavily.com/search";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final boolean enabled;
    private final String apiKey;
    private final Path cacheDir;
    private final RestTemplate restTemplate;

    @Autowired
    public TavilySearchService(@Value("${tavily.enabled:false}") boolean enabled,
                               @Value("${tavily.apiKey:}") String apiKey,
                               @Value("${tavily.cache-dir:cache/tavily}") String cacheDir) {
        this.enabled = enabled;
        this.apiKey = apiKey == null ? "" : apiKey.strip();
        this.cacheDir = Path.of(cacheDir);
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(ScoreConfig.TAVILY_CONNECT_TIMEOUT_MS);
        factory.setReadTimeout(ScoreConfig.TAVILY_READ_TIMEOUT_MS);
        this.restTemplate = new RestTemplate(factory);
    }

    /** API 是否可用（有開啟且有填金鑰）。不可用時仍可能從快取取得結果。 */
    public boolean isReady() {
        return enabled && !apiKey.isEmpty();
    }

    /**
     * 搜尋一個查詢，回傳最多 {@link ScoreConfig#TAVILY_MAX_RESULTS} 筆，tavilyRank 是在這個查詢中的名次。
     *
     * @throws TavilyUnavailableException API 無法使用，而且沒有快取
     */
    public List<SearchResult> search(String query) {
        return search(query, List.of());
    }

    /**
     * 同上，但只搜尋 includeDomains 裡的網域（§5.1 的 Q5：只搜尋求職平台）。空清單表示不限定。
     *
     * @throws TavilyUnavailableException API 無法使用，而且沒有快取
     */
    public List<SearchResult> search(String query, List<String> includeDomains) {
        if (query == null || query.isBlank()) return List.of();
        Map<String, Object> body = requestBody(query.strip(), includeDomains);
        Path cache = cacheFile(body);

        String fresh = readCache(cache, false);
        if (fresh != null) return parse(fresh);

        if (isReady()) {
            try {
                String json = callApi(body);
                writeCache(cache, json);
                return parse(json);
            } catch (HttpStatusCodeException e) {
                log.warn("Tavily 回傳 HTTP {}（查詢：{}）", e.getStatusCode().value(), query);
            } catch (RestClientException e) {
                log.warn("Tavily 呼叫失敗（查詢：{}）：{}", query, e.getClass().getSimpleName());
            }
        }

        String stale = readCache(cache, true);
        if (stale != null) return parse(stale);
        throw new TavilyUnavailableException(isReady() ? "Tavily API 錯誤" : "沒有設定 TAVILY_API_KEY");
    }

    static Map<String, Object> requestBody(String query) {
        return requestBody(query, List.of());
    }

    /**
     * §5.2 的 request body。欄位順序固定，快取的雜湊才會穩定。
     * 不限定網域時不放 include_domains，原本的快取檔名才不會變。
     */
    static Map<String, Object> requestBody(String query, List<String> includeDomains) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("query", query);
        body.put("search_depth", "basic");
        body.put("topic", "general");
        body.put("country", "taiwan");
        body.put("max_results", ScoreConfig.TAVILY_MAX_RESULTS);
        body.put("include_raw_content", "text");
        body.put("include_answer", false);
        if (includeDomains != null && !includeDomains.isEmpty()) body.put("include_domains", List.copyOf(includeDomains));
        return body;
    }

    private String callApi(Map<String, Object> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey);
        String json = restTemplate.postForObject(TAVILY_URL, new HttpEntity<>(body, headers), String.class);
        if (json == null) throw new RestClientException("空的回應");
        return json;
    }

    /** 解析 Tavily 回應的 results[]；沒有標題或網址的結果略過。公開給測試用。 */
    public static List<SearchResult> parse(String json) {
        List<SearchResult> results = new ArrayList<>();
        JsonNode root;
        try {
            root = JSON.readTree(json);
        } catch (IOException e) {
            return results;
        }
        JsonNode items = root.path("results");
        if (!items.isArray()) return results;
        for (JsonNode item : items) {
            String title = item.path("title").asText("").strip();
            String url = item.path("url").asText("").strip();
            if (url.isEmpty()) continue;
            if (title.isEmpty()) title = url;
            results.add(new SearchResult(title, url, item.path("content").asText("").strip(),
                    item.path("raw_content").asText("").strip(), item.path("score").asDouble(0),
                    results.size() + 1));
        }
        return results;
    }

    // ---------------- 快取 ----------------

    private Path cacheFile(Map<String, Object> body) {
        try {
            return cacheDir.resolve(HTMLHandler.sha1(JSON.writeValueAsString(body)) + ".json");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 讀快取；allowStale 為 false 時只讀 7 天內的。 */
    private static String readCache(Path f, boolean allowStale) {
        try {
            if (!Files.exists(f)) return null;
            long age = System.currentTimeMillis() - Files.getLastModifiedTime(f).toMillis();
            if (!allowStale && age > ScoreConfig.TAVILY_CACHE_TTL_MS) return null;
            return Files.readString(f, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    private static void writeCache(Path f, String json) {
        try {
            Files.createDirectories(f.getParent());
            Files.writeString(f, json, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // 快取失敗不影響結果
        }
    }
}
