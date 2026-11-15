package com.example.search.controller;

import com.example.search.model.SearchResult;
import com.example.search.service.TavilySearchService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.RestClientException;

import java.util.List;

@Controller
public class SearchController {

    private final TavilySearchService searchService;

    public SearchController(TavilySearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping("/")
    public String index(@RequestParam(value = "q", required = false) String q, Model model) {
        String query = q == null ? "" : q.trim();
        model.addAttribute("query", query);

        if (query.isEmpty()) {
            return "index";   // 首頁，還沒搜尋
        }

        model.addAttribute("searched", true);

        if (!searchService.isReady()) {
            model.addAttribute("message", "搜尋功能尚未設定：請確認 tavily.enabled=true 並設定 API 金鑰。");
            return "index";
        }

        try {
            long start = System.currentTimeMillis();
            List<SearchResult> results = searchService.search(query);
            long ms = System.currentTimeMillis() - start;

            model.addAttribute("results", results);
            model.addAttribute("elapsed", String.format("%.2f", ms / 1000.0));
            if (results.isEmpty()) {
                model.addAttribute("message", "沒有找到結果，換個關鍵字試試看。");
            }
        } catch (RestClientException e) {
            model.addAttribute("message", "暫時無法取得搜尋結果，請稍後再試。");
        }

        return "index";
    }
}
