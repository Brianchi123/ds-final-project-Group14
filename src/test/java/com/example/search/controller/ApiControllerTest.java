package com.example.search.controller;

import com.example.search.command.Facade;
import com.example.search.command.Signal;
import com.example.search.model.Period;
import com.example.search.model.Region;
import com.example.search.model.SearchRequest;
import com.example.search.model.SearchResponse;
import com.example.search.service.TavilyUnavailableException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ApiController.class, properties = "app.rate-limit.per-minute=1000")
class ApiControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private Facade facade;

    private static SearchResponse empty() {
        return new SearchResponse(List.of(), List.of(),
                new SearchResponse.Meta(List.of("行銷 實習"), List.of(), List.of(), 5, false, 0, 0, 0));
    }

    @Test
    void passesQueryAndPreferences() throws Exception {
        when(facade.distribute(eq(Signal.SEARCH), any())).thenReturn(empty());
        mvc.perform(get("/api/search").param("q", "  行銷 ").param("region", "台北").param("period", "summer"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meta.queries[0]").value("行銷 實習"))
                .andExpect(jsonPath("$.relatedTerms").isArray());
        ArgumentCaptor<SearchRequest> cap = ArgumentCaptor.forClass(SearchRequest.class);
        verify(facade).distribute(eq(Signal.SEARCH), cap.capture());
        assertEquals("行銷", cap.getValue().query());
        assertEquals(Region.TAIPEI, cap.getValue().preference().region());
        assertEquals(Period.SUMMER, cap.getValue().preference().period());
    }

    @Test
    void relatedParamUsesRelatedSignal() throws Exception {
        when(facade.distribute(eq(Signal.RELATED), any())).thenReturn(empty());
        mvc.perform(get("/api/search").param("q", "行銷").param("related", "社群經營").param("expand", "true"))
                .andExpect(status().isOk());
        ArgumentCaptor<SearchRequest> cap = ArgumentCaptor.forClass(SearchRequest.class);
        verify(facade).distribute(eq(Signal.RELATED), cap.capture());
        assertEquals("社群經營", cap.getValue().relatedTerm());
        assertEquals("行銷 社群經營", cap.getValue().searchQuery());
        assertEquals(true, cap.getValue().expand());
    }

    @Test
    void blankRelatedIsPlainSearch() throws Exception {
        when(facade.distribute(eq(Signal.SEARCH), any())).thenReturn(empty());
        mvc.perform(get("/api/search").param("q", "行銷").param("related", " ")).andExpect(status().isOk());
        verify(facade).distribute(eq(Signal.SEARCH), any());
    }

    @Test
    void blankQueryIs400() throws Exception {
        mvc.perform(get("/api/search").param("q", "   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("請輸入領域或技能"));
        mvc.perform(get("/api/search")).andExpect(status().isBadRequest());
        verify(facade, never()).distribute(any(), any());
    }

    @Test
    void tooLongQueryIs400() throws Exception {
        mvc.perform(get("/api/search").param("q", "行".repeat(31))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/search").param("q", "行".repeat(30)).param("region", "火星"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void tavilyUnavailableIs503() throws Exception {
        when(facade.distribute(eq(Signal.SEARCH), any())).thenThrow(new TavilyUnavailableException("沒有設定 TAVILY_API_KEY"));
        mvc.perform(get("/api/search").param("q", "行銷"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("搜尋服務暫時無法使用"));
    }
}
