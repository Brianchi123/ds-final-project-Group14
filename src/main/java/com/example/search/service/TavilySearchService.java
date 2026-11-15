package com.example.search.service;

import com.example.search.model.SearchResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 負責呼叫 Tavily Search API，並把回傳的 JSON 整理成 SearchResult 清單。
 */
@Service
public class TavilySearchService {

    private static final String TAVILY_URL = "https://api.tavily.com/search";

    @Value("${tavily.enabled:false}")
    private boolean enabled;

    @Value("${tavily.apiKey:}")
    private String apiKey;

    private final RestTemplate restTemplate = new RestTemplate();

    /** API 是否可用（有開啟且有填金鑰） */
    public boolean isReady() {
        return enabled && apiKey != null && !apiKey.isBlank();
    }

    @SuppressWarnings("unchecked")
    public List<SearchResult> search(String query) {
        List<SearchResult> results = new ArrayList<>();

        if (!isReady() || query == null || query.isBlank()) {
            return results;
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("query", query);
        body.put("max_results", 10);

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        ResponseEntity<Map<String, Object>> resp = restTemplate.postForEntity(
                TAVILY_URL, request, (Class<Map<String, Object>>) (Class<?>) Map.class);

        Map<String, Object> respBody = resp.getBody();
        if (respBody == null) {
            return results;
        }

        Object itemsObj = respBody.get("results");
        if (itemsObj instanceof List<?> items) {
            for (Object itemObj : items) {
                if (itemObj instanceof Map<?, ?> item) {
                    String title = asString(item.get("title"));
                    String url = asString(item.get("url"));
                    String content = asString(item.get("content"));
                    if (!title.isEmpty() && !url.isEmpty()) {
                        results.add(new SearchResult(title, url, shorten(content, 180)));
                    }
                }
            }
        }

        return results;
    }

    private static String asString(Object o) {
        return o == null ? "" : o.toString().trim();
    }

    private static String shorten(String text, int max) {
        if (text.length() <= max) {
            return text;
        }
        return text.substring(0, max) + "…";
    }
}
