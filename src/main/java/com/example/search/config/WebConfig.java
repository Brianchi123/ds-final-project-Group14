package com.example.search.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 只對 /api/search 限制次數；首頁、Stage 1、2 的展示頁與 API 不限制。 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final SearchRateLimitInterceptor rateLimit;

    public WebConfig(SearchRateLimitInterceptor rateLimit) {
        this.rateLimit = rateLimit;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(rateLimit).addPathPatterns("/api/search");
    }
}
