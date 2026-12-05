package com.example.search.service;

import java.io.IOException;

/**
 * 頁面讀得到（HTTP 200），但內容不能用來計分：軟 404、防爬蟲驗證頁、JavaScript 動態載入導致內文幾乎是空的。
 * 依 spec §11，root 遇到這種情況時改用 Tavily 的 raw_content（Stage 3 起）；子頁面直接略過。
 */
public class UnusablePageException extends IOException {
    public UnusablePageException(String reason) {
        super(reason);
    }
}
