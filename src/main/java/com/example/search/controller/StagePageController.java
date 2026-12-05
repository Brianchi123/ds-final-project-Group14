package com.example.search.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** 各 Stage 的展示頁（靜態頁面，資料由 /api/stageN 提供）。 */
@Controller
public class StagePageController {

    @GetMapping("/stage1")
    public String stage1() {
        return "forward:/stage1.html";
    }

    @GetMapping("/stage2")
    public String stage2() {
        return "forward:/stage2.html";
    }
}
