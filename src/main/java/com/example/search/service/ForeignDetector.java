package com.example.search.service;

import com.example.search.core.ScoreConfig;
import com.example.search.core.TextNormalizer;
import com.example.search.core.UrlNormalizer;

import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * §6.12 可能不在台灣的實習：只看 root 的標題與網域。
 * <ul>
 *   <li>標題有出國實習的詞（{@link ScoreConfig#FOREIGN_INTERN_WORDS}，如「美國實習」）→ 算。</li>
 *   <li>標題有台灣的地名（{@link ScoreConfig#TAIWAN_WORDS}）→ 不算。</li>
 *   <li>標題有簡體字詞（{@link ScoreConfig#SIMPLIFIED_WORDS}）、國外地名
 *       （{@link ScoreConfig#FOREIGN_PLACE_WORDS}，後面接 {@link ScoreConfig#FOREIGN_PLACE_EXCEPT_NEXT} 的字不算），
 *       或網域結尾是 .cn、.hk、.sg、.mo → 算。</li>
 * </ul>
 * 地名用字面比對，英文不分大小寫、要有字邊界。
 */
public final class ForeignDetector {

    private static final Pattern TAIWAN = words(ScoreConfig.TAIWAN_WORDS, "");
    private static final Pattern SIMPLIFIED = words(ScoreConfig.SIMPLIFIED_WORDS, "");
    private static final Pattern PLACE = words(ScoreConfig.FOREIGN_PLACE_WORDS,
            "(?![" + ScoreConfig.FOREIGN_PLACE_EXCEPT_NEXT + "])");
    private static final Pattern ABROAD = words(ScoreConfig.FOREIGN_INTERN_WORDS, "");

    private ForeignDetector() {
    }

    public static boolean isNonTaiwan(String title, String url) {
        String t = TextNormalizer.normalize(title == null ? "" : title);
        if (ABROAD.matcher(t).find()) return true;
        if (TAIWAN.matcher(t).find()) return false;
        if (SIMPLIFIED.matcher(t).find() || PLACE.matcher(t).find()) return true;
        String host = url == null ? "" : UrlNormalizer.host(url).toLowerCase(Locale.ROOT);
        return ScoreConfig.FOREIGN_HOST_SUFFIXES.stream().anyMatch(host::endsWith);
    }

    /** 長詞優先；英文詞前後不能接英數字（§規則：英文用字邊界）。 */
    private static Pattern words(java.util.List<String> list, String suffix) {
        String alt = list.stream()
                .sorted((a, b) -> b.length() - a.length())
                .map(w -> w.chars().allMatch(c -> c < 128)
                        ? "(?<![a-z0-9])" + Pattern.quote(w) + "(?![a-z0-9])" : Pattern.quote(w))
                .collect(Collectors.joining("|"));
        return Pattern.compile("(?:" + alt + ")" + suffix, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }
}
