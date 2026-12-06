package com.example.search.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;

/**
 * §8.4：/api/search 每個 IP 每分鐘最多 {@code app.rate-limit.per-minute} 次（預設 5）。超過時回 429，
 * 內容是 {@code {"error": "…"}}（和其他錯誤回應一樣，前端直接顯示），並帶 Retry-After header。
 *
 * <p>用戶端 IP：預設用連線的來源位址。部署在反向代理後面時（Render 等平台），所有請求的來源位址都是代理，
 * 要設定 {@code app.rate-limit.client-ip-header}（例如 X-Forwarded-For），改用 header 裡的第一個位址。
 * 這個 header 用戶端可以自己偽造，所以只能擋一般的濫用，不是安全機制。
 */
@Component
public class SearchRateLimitInterceptor implements HandlerInterceptor {

    private static final long WINDOW_MS = 60_000;

    private final RateLimiter limiter;
    private final int perMinute;
    private final String clientIpHeader;

    public SearchRateLimitInterceptor(@Value("${app.rate-limit.per-minute:5}") int perMinute,
                                      @Value("${app.rate-limit.client-ip-header:}") String clientIpHeader) {
        this.perMinute = perMinute;
        this.clientIpHeader = clientIpHeader == null ? "" : clientIpHeader.strip();
        this.limiter = new RateLimiter(perMinute, WINDOW_MS, System::currentTimeMillis);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        long waitMs = limiter.tryAcquire(clientIp(request));
        if (waitMs == 0) return true;
        long seconds = Math.max(1, (waitMs + 999) / 1000);
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", String.valueOf(seconds));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"error\":\"搜尋太頻繁：每分鐘最多 " + perMinute + " 次，請 " + seconds
                + " 秒後再試\"}");
        return false;
    }

    String clientIp(HttpServletRequest request) {
        if (!clientIpHeader.isEmpty()) {
            String v = request.getHeader(clientIpHeader);
            if (v != null && !v.isBlank()) return v.split(",", 2)[0].strip();
        }
        return request.getRemoteAddr();
    }
}
