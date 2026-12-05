package com.example.search.service;

/** Tavily 無法使用（沒有金鑰、API 錯誤），而且沒有快取可用（§11：回 503）。 */
public class TavilyUnavailableException extends RuntimeException {
    public TavilyUnavailableException(String message) {
        super(message);
    }
}
