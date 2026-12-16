package com.example.search.service;

import com.example.search.core.TextNormalizer;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * §6.12 可能已過期的公告：標題裡最大的年份早於今年。
 * <ul>
 *   <li>西元：2010～2039（「2025年暑期實習生」「Summer 2027」）。</li>
 *   <li>民國：三位數加「年」「年度」（「111年實習」→ 2022）；加「學年」「學年度」時算到隔年
 *       （114 學年是 2025 年 8 月到 2026 年 7 月 → 2026）。</li>
 * </ul>
 * 一個標題有好幾個年份時取最大的（「2026 外商實習…2027 實習在收」算 2027）。
 */
public final class ExpiryDetector {

    private static final Pattern AD = Pattern.compile("(?<!\\d)(20[1-3]\\d)(?!\\d)");
    private static final Pattern ROC = Pattern.compile("(?<!\\d)(1[0-4]\\d)\\s*(學年度|學年|年度|年)");
    private static final int ROC_OFFSET = 1911;

    private ExpiryDetector() {
    }

    /** 標題裡最大的年份（西元）；沒有年份時是 0。 */
    public static int latestYear(String title) {
        if (title == null || title.isBlank()) return 0;
        String t = TextNormalizer.normalize(title);
        int max = 0;
        Matcher m = AD.matcher(t);
        while (m.find()) max = Math.max(max, Integer.parseInt(m.group(1)));
        m = ROC.matcher(t);
        while (m.find()) {
            int year = Integer.parseInt(m.group(1)) + ROC_OFFSET + (m.group(2).startsWith("學年") ? 1 : 0);
            max = Math.max(max, year);
        }
        return max;
    }

    /** 最大年份早於 currentYear 時回傳那個年份，否則 0。 */
    public static int expiredYear(String title, int currentYear) {
        int y = latestYear(title);
        return y > 0 && y < currentYear ? y : 0;
    }
}
