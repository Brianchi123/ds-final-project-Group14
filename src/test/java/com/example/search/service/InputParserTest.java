package com.example.search.service;

import com.example.search.model.Period;
import com.example.search.model.Region;
import com.example.search.model.SearchRequest;
import com.example.search.model.UserPreference;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** §4.3 讀懂輸入。 */
class InputParserTest {

    private static void check(String input, String query, Region region, Period period) {
        SearchRequest r = InputParser.parse(SearchRequest.of(input));
        assertEquals(query, r.query(), input);
        assertEquals(new UserPreference(region, period), r.preference(), input);
    }

    @Test
    void dropsWordsThatOnlyMeanInternship() {
        check("永豐金控 實習", "永豐金控", Region.ANY, Period.ANY);
        check("永豐金控實習", "永豐金控", Region.ANY, Period.ANY);
        check("行銷實習生", "行銷", Region.ANY, Period.ANY);
        check("行銷 實習生 徵才", "行銷", Region.ANY, Period.ANY);
        check("marketing intern", "marketing", Region.ANY, Period.ANY);
        check("NVIDIA Internship", "NVIDIA", Region.ANY, Period.ANY);
    }

    @Test
    void regionAndPeriodBecomePreferences() {
        check("PM 台北", "PM", Region.TAIPEI, Period.ANY);
        check("台北行銷實習", "行銷", Region.TAIPEI, Period.ANY);
        check("設計 暑期實習", "設計", Region.ANY, Period.SUMMER);
        check("臺中市 會計 學期實習", "會計", Region.TAICHUNG, Period.SEMESTER);
        check("行銷 北部", "行銷", Region.NORTH, Period.ANY);
        check("Python remote", "Python", Region.REMOTE, Period.ANY);
    }

    @Test
    void keepsNamesAndOtherInput() {
        check("台中銀行", "台中銀行", Region.ANY, Period.ANY);
        check("台北富邦銀行 實習", "台北富邦銀行", Region.ANY, Period.ANY);
        check("software engineering", "software engineering", Region.ANY, Period.ANY);
        check("校外實習", "校外實習", Region.ANY, Period.ANY);
        check("internal audit", "internal audit", Region.ANY, Period.ANY);
        check("實習", "實習", Region.ANY, Period.ANY);
        check("台北 實習", "台北 實習", Region.ANY, Period.ANY);   // 沒有剩下領域，照原樣
    }

    @Test
    void menuChoiceWins() {
        SearchRequest r = InputParser.parse(new SearchRequest("行銷 台北",
                new UserPreference(Region.KAOHSIUNG, Period.ANY), false));
        assertEquals("行銷", r.query());
        assertEquals(Region.KAOHSIUNG, r.preference().region());
    }
}
