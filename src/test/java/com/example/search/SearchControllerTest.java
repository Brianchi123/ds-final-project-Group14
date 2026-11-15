package com.example.search;

import com.example.search.controller.SearchController;
import com.example.search.model.SearchResult;
import com.example.search.service.TavilySearchService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SearchController.class)
class SearchControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private TavilySearchService service;

    @Test
    void showsResults() throws Exception {
        when(service.isReady()).thenReturn(true);
        when(service.search(anyString())).thenReturn(List.of(
                new SearchResult("Data structure - Wikipedia", "https://en.wikipedia.org/wiki/Data_structure", "A data structure is...")));
        mvc.perform(get("/").param("q", "data structures"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Data structure - Wikipedia")))
                .andExpect(content().string(containsString("筆結果")));
    }

    @Test
    void showsNoResultMessage() throws Exception {
        when(service.isReady()).thenReturn(true);
        when(service.search(anyString())).thenReturn(List.of());
        mvc.perform(get("/").param("q", "asdkjqwe"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("沒有找到結果")));
    }
}
