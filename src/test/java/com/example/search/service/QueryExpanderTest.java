package com.example.search.service;

import com.example.search.model.Period;
import com.example.search.model.Region;
import com.example.search.model.SearchRequest;
import com.example.search.model.UserPreference;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class QueryExpanderTest {

    private final QueryExpander expander = new QueryExpander();

    private List<String> expand(String q, Region r, Period p) {
        return expander.expand(new SearchRequest(q, new UserPreference(r, p), false));
    }

    @Test
    void chineseInDictionary() {
        assertEquals(List.of("行銷 實習", "行銷 實習生 招募", "marketing internship Taiwan"),
                expand("行銷", Region.ANY, Period.ANY));
    }

    @Test
    void chineseNotInDictionaryHasNoQ3() {
        assertEquals(List.of("咖啡師 實習", "咖啡師 實習生 招募"), expand("咖啡師", Region.ANY, Period.ANY));
    }

    @Test
    void englishInDictionaryUsesChineseForQ1Q2() {
        assertEquals(List.of("行銷 實習", "行銷 實習生 招募", "Marketing internship Taiwan"),
                expand("Marketing", Region.ANY, Period.ANY));
    }

    @Test
    void englishNotInDictionaryUsesEnglishAndDropsDuplicate() {
        assertEquals(List.of("rust internship Taiwan", "rust intern hiring Taiwan"),
                expand("rust", Region.ANY, Period.ANY));
    }

    @Test
    void preferenceAddsQ4() {
        assertEquals(List.of("行銷 實習", "行銷 實習生 招募", "marketing internship Taiwan", "行銷 暑期實習 台北"),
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
        assertEquals(List.of("行銷 社群經營 實習", "行銷 社群經營 實習生 招募", "行銷 社群經營 實習 台北"),
                expander.expand(req));
    }

    @Test
    void dictionaryHasAboutFortyFields() {
        assertTrue(FieldDictionary.size() >= 40);
    }
}
