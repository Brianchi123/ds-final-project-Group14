package com.example.search.controller;

import com.example.search.model.Period;
import com.example.search.model.Region;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * 首頁（Stage 3 搜尋）。頁面本身只帶入表單的值；搜尋結果由前端呼叫 /api/search 取得，
 * 才能在搜尋中顯示 loading、停用按鈕（§8.3）。/?q=行銷&region=TAIPEI&related=數位行銷&expand=true 這種網址可以直接分享。
 */
@Controller
public class SearchController {

    @GetMapping("/")
    public String index(@RequestParam(value = "q", required = false) String q,
                        @RequestParam(value = "region", required = false) String region,
                        @RequestParam(value = "period", required = false) String period,
                        @RequestParam(value = "related", required = false) String related,
                        @RequestParam(value = "expand", defaultValue = "false") boolean expand,
                        Model model) {
        model.addAttribute("query", q == null ? "" : q.strip());
        model.addAttribute("related", related == null ? "" : related.strip());
        model.addAttribute("expand", expand);
        model.addAttribute("region", parseOrAny(() -> Region.fromParam(region), Region.ANY).name());
        model.addAttribute("period", parseOrAny(() -> Period.fromParam(period), Period.ANY).name());
        model.addAttribute("regions", List.of(Region.values()));
        model.addAttribute("periods", List.of(Period.values()));
        return "index";
    }

    /** 網址上的偏好值不合法時當成「不限」，頁面照常顯示。 */
    private static <T> T parseOrAny(java.util.function.Supplier<T> parse, T any) {
        try {
            return parse.get();
        } catch (IllegalArgumentException e) {
            return any;
        }
    }
}
