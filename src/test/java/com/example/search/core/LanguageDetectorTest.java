package com.example.search.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LanguageDetectorTest {

    @Test
    void detectsQueryLanguage() {
        assertTrue(LanguageDetector.containsHan("行銷"));
        assertTrue(LanguageDetector.containsHan("Python 工程"));
        assertFalse(LanguageDetector.containsHan("marketing"));
    }

    @Test
    void detectsPageLanguage() {
        assertEquals("zh", LanguageDetector.pageLang("暑期實習生招募 Summer Internship 2027"));
        assertEquals("en", LanguageDetector.pageLang("Summer Internship Program, Taipei office. 台北"));
        assertEquals("en", LanguageDetector.pageLang(""));
    }
}
