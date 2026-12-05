package com.example.search.core;

/** 判斷文字是中文還是英文（§5.1 查詢語言、§4.3 F3 結果的語言標籤）。 */
public final class LanguageDetector {

    private LanguageDetector() {
    }

    /** 含任何漢字就視為中文（§5.1）。 */
    public static boolean containsHan(String s) {
        return s != null && s.codePoints().anyMatch(LanguageDetector::isHan);
    }

    /** 頁面語言："zh" 或 "en"。漢字數 × {@link ScoreConfig#LANG_HAN_TO_LATIN_RATIO} ≥ 英文字母數時視為中文。 */
    public static String pageLang(String text) {
        if (text == null) return "en";
        long han = 0;
        long latin = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (isHan(cp)) han++;
            else if ((cp >= 'a' && cp <= 'z') || (cp >= 'A' && cp <= 'Z')) latin++;
            i += Character.charCount(cp);
        }
        return han > 0 && han * ScoreConfig.LANG_HAN_TO_LATIN_RATIO >= latin ? "zh" : "en";
    }

    private static boolean isHan(int cp) {
        return Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN;
    }
}
