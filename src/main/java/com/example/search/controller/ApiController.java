package com.example.search.controller;

import com.example.search.model.Stage1Report;
import com.example.search.model.Stage2Report;
import com.example.search.service.Stage1Ranker;
import com.example.search.service.Stage2Ranker;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** §8.2 的 JSON API。目前有 /api/stage1、/api/stage2；/api/search 之後加。 */
@RestController
public class ApiController {

    private final Path stage1UrlFile;
    private final Stage1Ranker stage1Ranker = new Stage1Ranker();
    private final Stage2Ranker stage2Ranker = new Stage2Ranker();

    public ApiController(@Value("${app.stage1-urls:data/stage1_urls.txt}") String stage1UrlFile) {
        this.stage1UrlFile = Path.of(stage1UrlFile);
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
