package com.example.search.service;

import com.example.search.model.Period;
import com.example.search.model.Region;
import com.example.search.model.SearchRequest;
import com.example.search.model.UserPreference;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class QueryExpanderTest {

    private final QueryExpander expander = new QueryExpander();

    private List<String> expand(String q, Region r, Period p) {
        return expander.expand(new SearchRequest(q, new UserPreference(r, p), false));
    }

    @Test
    void chineseInDictionary() {
        assertEquals(List.of("行銷 實習", "行銷 實習生 招募", "marketing internship Taiwan",
                "行銷 實習生（求職平台）"), expand("行銷", Region.ANY, Period.ANY));
    }

    @Test
    void chineseNotInDictionaryHasNoQ3() {
        assertEquals(List.of("咖啡師 實習", "咖啡師 實習生 招募", "咖啡師 實習生（求職平台）"), expand("咖啡師", Region.ANY, Period.ANY));
    }

    @Test
    void englishInDictionaryUsesChineseForQ1Q2() {
        assertEquals(List.of("行銷 實習", "行銷 實習生 招募", "Marketing internship Taiwan",
                "行銷 實習生（求職平台）"),
                expand("Marketing", Region.ANY, Period.ANY));
    }

    @Test
    void englishNotInDictionaryUsesEnglishAndDropsDuplicate() {
        assertEquals(List.of("rust internship Taiwan", "rust intern hiring Taiwan",
                "rust intern（求職平台）"),
                expand("rust", Region.ANY, Period.ANY));
    }

    @Test
    void preferenceAddsQ4() {
        assertEquals(List.of("行銷 實習", "行銷 實習生 招募", "marketing internship Taiwan", "行銷 暑期實習 台北",
                "行銷 實習生（求職平台）"),
                expand("行銷", Region.TAIPEI, Period.SUMMER));
        assertEquals("行銷 學期實習", expand("行銷", Region.ANY, Period.SEMESTER).get(3));
        assertEquals("行銷 實習 遠端", expand("行銷", Region.REMOTE, Period.ANY).get(3));
        assertEquals("rust 實習 新竹", expand("rust", Region.HSINCHU, Period.ANY).get(2));
    }

    @Test
    void wholeRegionUsesItsMainCityInQ4() {
        assertEquals("行銷 實習 台中", expand("行銷", Region.CENTRAL, Period.ANY).get(3));
        assertEquals("行銷 暑期實習 高雄", expand("行銷", Region.SOUTH, Period.SUMMER).get(3));
    }

    @Test
    void relatedTermIsAppendedToTheQuery() {
        SearchRequest req = new SearchRequest("行銷", new UserPreference(Region.TAIPEI, Period.ANY), false, "社群經營");
        assertEquals(List.of("行銷 社群經營 實習", "行銷 社群經營 實習生 招募", "行銷 社群經營 實習 台北",
                "行銷 社群經營 實習生（求職平台）"),
                expander.expand(req));
    }

    @Test
    void q5SearchesJobPlatforms() {
        List<String> qs = expand("行銷", Region.ANY, Period.ANY);
        String q5 = qs.get(qs.size() - 1);
        assertEquals(java.util.Optional.of("行銷 實習生"), QueryExpander.platformText(q5));
        assertTrue(QueryExpander.platformText(qs.get(0)).isEmpty());
    }

    @Test
    void dictionaryHasAboutFortyFields() {
        assertTrue(FieldDictionary.size() >= 40);
    }

    @Test
    void companyNamesAreTranslated() {
        // 英文公司名也用中文查 Q1、Q2：台灣的實習公告多半寫「輝達」或「NVIDIA」加中文
        assertEquals(List.of("NVIDIA 徵才 官網", "輝達 實習", "輝達 實習生 招募", "NVIDIA internship Taiwan", "輝達 實習生（求職平台）"),
                expander.expand("NVIDIA", UserPreference.NONE));
        assertEquals(List.of("輝達 徵才 官網", "輝達 實習", "輝達 實習生 招募", "nvidia internship Taiwan", "輝達 實習生（求職平台）"),
                expander.expand("輝達", UserPreference.NONE));
    }

    @Test
    void multiWordInputIsTranslatedWordByWord() {
        assertEquals(Optional.of("nvidia marketing"), FieldDictionary.toEnglish("nvidia 行銷"));
        assertEquals(Optional.of("tsmc software engineering"), FieldDictionary.toEnglish("台積電 軟體工程"));
        assertEquals(Optional.empty(), FieldDictionary.toEnglish("行銷 社群經營"));      // 有中文詞查不到
        assertEquals(Optional.of("google 行銷"), FieldDictionary.toChinese("google marketing"));
        assertEquals(Optional.empty(), FieldDictionary.toChinese("deep learning"));     // 一個都翻不到
        assertEquals(List.of("nvidia 徵才 官網", "nvidia 行銷 實習", "nvidia 行銷 實習生 招募", "nvidia marketing internship Taiwan",
                "nvidia 行銷 實習生（求職平台）"),
                expander.expand("nvidia 行銷", UserPreference.NONE));
    }
}
