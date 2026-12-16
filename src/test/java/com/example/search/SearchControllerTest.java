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
    void regionSelectIsGroupedByArea() throws Exception {
        mvc.perform(get("/").param("q", "行銷").param("region", "CENTRAL"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<optgroup label=\"中部\">")))
                .andExpect(content().string(containsString("value=\"CENTRAL\" selected")))
                .andExpect(content().string(containsString(">整個中部<")))
                .andExpect(content().string(containsString(">彰化<")))
                .andExpect(content().string(containsString(">遠端<")));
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

    /** §8.5 PWA：首頁連到 manifest 並載入註冊 service worker 的 tree.js；三個檔案都要能取得。 */
    @Test
    void servesPwaAssets() throws Exception {
        mvc.perform(get("/"))
                .andExpect(content().string(containsString("rel=\"manifest\" href=\"/manifest.webmanifest\"")))
                .andExpect(content().string(containsString("src=\"/tree.js\"")));
        mvc.perform(get("/manifest.webmanifest"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"display\": \"standalone\"")));
        mvc.perform(get("/sw.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/api/")));
        mvc.perform(get("/tree.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("serviceWorker.register('/sw.js')")));
    }
}
