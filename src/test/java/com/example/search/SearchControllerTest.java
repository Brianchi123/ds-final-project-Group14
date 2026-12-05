package com.example.search;

import com.example.search.controller.SearchController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 首頁只帶入表單值，結果由前端呼叫 /api/search（見 ApiControllerTest）。 */
@WebMvcTest(SearchController.class)
class SearchControllerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void homePageHasFormAndPreferences() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"region\"")))
                .andExpect(content().string(containsString("新竹")))
                .andExpect(content().string(containsString("學期")));
    }

    @Test
    void prefillsQueryAndPreferences() throws Exception {
        mvc.perform(get("/").param("q", "行銷").param("region", "TAIPEI").param("period", "SUMMER"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"行銷\"")))
                .andExpect(content().string(containsString("value=\"TAIPEI\" selected")))
                .andExpect(content().string(containsString("value=\"SUMMER\" selected")));
    }

    @Test
    void invalidPreferenceFallsBackToAny() throws Exception {
        mvc.perform(get("/").param("q", "行銷").param("region", "火星"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"ANY\" selected")));
    }

    @Test
    void escapesQuery() throws Exception {
        mvc.perform(get("/").param("q", "<script>"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"&lt;script&gt;\"")));
    }
}
