package com.example.search.model;

import com.example.search.core.ScoreConfig;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * F2 實習地區：區域（北部、中部…）與縣市，加上遠端。label 對應 ScoreConfig.REGION_SYNONYMS
 * （縣市）或 ScoreConfig.REGION_GROUPS（區域）的鍵。宣告順序就是選單順序：每個區域後面接它的縣市。
 */
public enum Region {
    ANY("不限"),
    NORTH("北部"), KEELUNG("基隆"), TAIPEI("台北"), NEW_TAIPEI("新北"), TAOYUAN("桃園"), HSINCHU("新竹"), YILAN("宜蘭"),
    CENTRAL("中部"), MIAOLI("苗栗"), TAICHUNG("台中"), CHANGHUA("彰化"), NANTOU("南投"), YUNLIN("雲林"),
    SOUTH("南部"), CHIAYI("嘉義"), TAINAN("台南"), KAOHSIUNG("高雄"), PINGTUNG("屏東"),
    EAST("東部"), HUALIEN("花蓮"), TAITUNG("台東"),
    ISLANDS("離島"), PENGHU("澎湖"), KINMEN("金門"), LIENCHIANG("連江"),
    REMOTE("遠端");

    private final String label;

    Region(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 是不是區域（北部、中部、南部、東部、離島）。 */
    public boolean isGroup() {
        return ScoreConfig.REGION_GROUPS.containsKey(label);
    }

    /** 區域裡的縣市；縣市、遠端、不限是空清單。 */
    public List<Region> members() {
        return ScoreConfig.REGION_GROUPS.getOrDefault(label, List.of()).stream().map(Region::byLabel).toList();
    }

    /** 縣市所屬的區域；區域本身、遠端、不限是 null。 */
    public Region group() {
        if (isGroup()) return null;
        return groups().stream().filter(g -> g.members().contains(this)).findFirst().orElse(null);
    }

    /** 地區查詢（Q4）用的詞：區域用主要城市（ScoreConfig.REGION_QUERY_CITY），其他用 label。 */
    public String queryTerm() {
        return ScoreConfig.REGION_QUERY_CITY.getOrDefault(label, label);
    }

    /** 選單上的文字：區域是「整個北部」。 */
    public String optionText() {
        return isGroup() ? "整個" + label : label;
    }

    /** 所有區域，依宣告順序。 */
    public static List<Region> groups() {
        return Arrays.stream(values()).filter(Region::isGroup).toList();
    }

    static Region byLabel(String label) {
        for (Region r : values()) {
            if (r.label.equals(label)) return r;
        }
        throw new IllegalStateException("ScoreConfig.REGION_GROUPS 有 Region 沒有的地區：" + label);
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
