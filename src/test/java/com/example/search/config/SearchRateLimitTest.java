package com.example.search.config;

import com.example.search.command.Facade;
import com.example.search.controller.ApiController;
import com.example.search.model.SearchResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ApiController.class, properties = "app.rate-limit.client-ip-header=X-Forwarded-For")
@Import({WebConfig.class, SearchRateLimitInterceptor.class})
class SearchRateLimitTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private Facade facade;

    @Test
    void sixthSearchInAMinuteIs429() throws Exception {
        when(facade.distribute(any(), any())).thenReturn(new SearchResponse(List.of(), List.of(),
                new SearchResponse.Meta(List.of(), List.of(), List.of(), 0, false, 0, 0, 0)));
        for (int i = 0; i < 5; i++) {
            mvc.perform(get("/api/search").param("q", "行銷").header("X-Forwarded-For", "203.0.113.7, 10.0.0.1"))
                    .andExpect(status().isOk());
        }
        mvc.perform(get("/api/search").param("q", "行銷").header("X-Forwarded-For", "203.0.113.7"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.startsWith("搜尋太頻繁：每分鐘最多 5 次")));
        verify(facade, times(5)).distribute(any(), any());   // 第 6 次沒有呼叫 Tavily

        // 另一個 IP 不受影響；Stage 1、2 的 API 不限制
        mvc.perform(get("/api/search").param("q", "行銷").header("X-Forwarded-For", "198.51.100.2"))
                .andExpect(status().isOk());
    }
}
