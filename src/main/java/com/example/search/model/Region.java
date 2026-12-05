package com.example.search.model;

import java.util.Locale;

/** F2 實習地區。label 對應 ScoreConfig.REGION_SYNONYMS 的鍵。 */
public enum Region {
    ANY("不限"), TAIPEI("台北"), NEW_TAIPEI("新北"), TAOYUAN("桃園"), HSINCHU("新竹"),
    TAICHUNG("台中"), TAINAN("台南"), KAOHSIUNG("高雄"), REMOTE("遠端");

    private final String label;

    Region(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 接受 enum 名稱（不分大小寫）或中文名稱；空白或 null 是「不限」。其他值丟出 IllegalArgumentException。 */
    public static Region fromParam(String s) {
        if (s == null || s.isBlank()) return ANY;
        String v = s.trim();
        for (Region r : values()) {
            if (r.name().equals(v.toUpperCase(Locale.ROOT)) || r.label.equals(v)) return r;
        }
        throw new IllegalArgumentException("不支援的地區：" + v);
    }
}
