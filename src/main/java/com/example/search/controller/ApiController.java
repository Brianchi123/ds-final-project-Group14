package com.example.search.controller;

import com.example.search.command.Facade;
import com.example.search.command.Signal;
import com.example.search.model.Period;
import com.example.search.model.Region;
import com.example.search.model.SearchRequest;
import com.example.search.model.SearchResponse;
import com.example.search.model.Stage1Report;
import com.example.search.model.UserPreference;
import com.example.search.model.Stage2Report;
import com.example.search.service.Stage1Ranker;
import com.example.search.service.Stage2Ranker;
import com.example.search.service.TavilyUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** §8.2 的 JSON API：/api/search（Stage 3）、/api/stage1、/api/stage2。 */
@RestController
public class ApiController {

    private final Path stage1UrlFile;
    private final Stage1Ranker stage1Ranker = new Stage1Ranker();
    private final Stage2Ranker stage2Ranker = new Stage2Ranker();
    private final Facade facade;

    public ApiController(@Value("${app.stage1-urls:data/stage1_urls.txt}") String stage1UrlFile, Facade facade) {
        this.stage1UrlFile = Path.of(stage1UrlFile);
        this.facade = facade;
    }

    /**
     * Stage 3、4 搜尋。q 不可空白、最多 30 字；region、period 接受 enum 名稱（TAIPEI、SUMMER）或中文（台北、暑期）。
     * expand=true 時自動延伸一輪；related 有值時以「q + related」重新搜尋（點選相關詞）。
     */
    @GetMapping("/api/search")
    public SearchResponse search(@RequestParam(value = "q", required = false) String q,
                                 @RequestParam(value = "region", required = false) String region,
                                 @RequestParam(value = "period", required = false) String period,
                                 @RequestParam(value = "expand", defaultValue = "false") boolean expand,
                                 @RequestParam(value = "related", required = false) String related) {
        SearchRequest request = new SearchRequest(q,
                new UserPreference(Region.fromParam(region), Period.fromParam(period)), expand, related);
        return facade.distribute(request.relatedTerm() == null ? Signal.SEARCH : Signal.RELATED, request);
    }

    /** §11：輸入不合法 → 400。 */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }

    /** §11：沒有金鑰或 API 錯誤，而且沒有快取 → 503。原因只寫在伺服器 log，不回傳細節。 */
    @ExceptionHandler(TavilyUnavailableException.class)
    public ResponseEntity<Map<String, String>> unavailable(TavilyUnavailableException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", "搜尋服務暫時無法使用"));
    }

    @GetMapping("/api/stage1")
    public Stage1Report stage1() throws IOException {
        if (!Files.exists(stage1UrlFile)) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "找不到網址檔：" + stage1UrlFile);
        }
        return stage1Ranker.run(stage1UrlFile);
    }

    @GetMapping("/api/stage2")
    public Stage2Report stage2() throws IOException {
        if (!Files.exists(stage1UrlFile)) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "找不到網址檔：" + stage1UrlFile);
        }
        return stage2Ranker.run(stage1UrlFile);
    }
}
