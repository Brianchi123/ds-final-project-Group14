package com.example.search.core;

import java.text.Normalizer;
import java.util.Locale;

/** §6.1 前處理：NFKC（全形轉半形）、英文轉小寫、空白整理（保留換行，供年資句斷句用）。 */
public final class TextNormalizer {

    private TextNormalizer() {
    }

    public static String normalize(String s) {
        if (s == null || s.isEmpty()) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        n = n.replaceAll("[\\h\\x0B\\f\\r]+", " ");   // 水平空白合成一個空格
        n = n.replaceAll(" *\\n[\\n ]*", "\n");         // 連續換行合成一個
        return n.trim();
    }
}
