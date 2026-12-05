package com.example.search.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class ExperienceDetectorTest {

    private static boolean hit(String s) {
        return ExperienceDetector.isRequirement(TextNormalizer.normalize(s));
    }

    @ParameterizedTest
    @ValueSource(strings = {"需 2 年以上相關工作經驗", "兩年以上行銷經驗", "相關經驗 1 年", "須具備3年以上經驗",
            "3+ years of experience", "At least 2 years in marketing", "5 years of relevant industry experience",
            "Minimum of 3 years"})
    void detectsRequirement(String s) {
        assertTrue(hit(s), s);
    }

    @ParameterizedTest
    @ValueSource(strings = {"經驗不拘", "具相關經驗佳", "Experience is a plus", "無經驗可", "No experience required",
            "0 years of experience", "工作經驗：不限"})
    void ignoresNonRequirement(String s) {
        assertFalse(hit(s), s);
    }

    @Test
    void tenYearsIsNotTheZeroYearsException() {
        assertTrue(hit("10 years of experience"));
    }

    @Test
    void countsSentences() {
        String text = TextNormalizer.normalize("需 2 年以上經驗。工作地點台北。At least 3 years required. 經驗不拘\n3+ years of experience");
        assertEquals(3, ExperienceDetector.count(text));
    }

    @Test
    void doesNotSplitOnDecimalPoint() {
        assertEquals(1, ExperienceDetector.count(TextNormalizer.normalize("Requires 3.5 years or at least 3 years")));
    }
}
