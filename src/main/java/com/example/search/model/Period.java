package com.example.search.model;

import java.util.Locale;

/** F2 實習期別。label 對應 ScoreConfig.PERIOD_SYNONYMS 的鍵。 */
public enum Period {
    ANY("不限"), SUMMER("暑期"), SEMESTER("學期");

    private final String label;

    Period(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 接受 enum 名稱（不分大小寫）或中文名稱；空白或 null 是「不限」。其他值丟出 IllegalArgumentException。 */
    public static Period fromParam(String s) {
        if (s == null || s.isBlank()) return ANY;
        String v = s.trim();
        for (Period p : values()) {
            if (p.name().equals(v.toUpperCase(Locale.ROOT)) || p.label.equals(v)) return p;
        }
        throw new IllegalArgumentException("不支援的期別：" + v);
    }
}
