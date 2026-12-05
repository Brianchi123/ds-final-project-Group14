package com.example.search.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * §5.3 網址正規化：去掉 #fragment、結尾的 /、追蹤參數與語言參數（{@link ScoreConfig#DROP_QUERY_PARAMS}）；scheme 與 host 轉小寫。
 * 用字串處理而不是 java.net.URI，因為網址常含未編碼的中文。
 */
public final class UrlNormalizer {

    private UrlNormalizer() {
    }

    public static String normalize(String url) {
        if (url == null) return null;
        String s = url.trim();
        int hash = s.indexOf('#');
        if (hash >= 0) s = s.substring(0, hash);

        String query = null;
        int q = s.indexOf('?');
        if (q >= 0) {
            query = s.substring(q + 1);
            s = s.substring(0, q);
        }

        // scheme://authority/path
        int schemeEnd = s.indexOf("://");
        if (schemeEnd >= 0) {
            int authEnd = s.indexOf('/', schemeEnd + 3);
            if (authEnd < 0) authEnd = s.length();
            String head = s.substring(0, authEnd).toLowerCase(Locale.ROOT);
            String path = s.substring(authEnd);
            s = head + path;
        }
        while (s.endsWith("/") && (schemeEnd < 0 || s.length() > schemeEnd + 3)) {
            s = s.substring(0, s.length() - 1);
        }

        if (query != null && !query.isEmpty()) {
            List<String> kept = new ArrayList<>();
            for (String param : query.split("&")) {
                if (param.isEmpty()) continue;
                String key = param.split("=", 2)[0].toLowerCase(Locale.ROOT);
                if (key.startsWith("utm_") || ScoreConfig.DROP_QUERY_PARAMS.contains(key)) continue;
                kept.add(param);
            }
            if (!kept.isEmpty()) s = s + "?" + String.join("&", kept);
        }
        return s;
    }

    /** 取出小寫的 host（不含 port）；解析不了就回傳空字串。 */
    public static String host(String url) {
        if (url == null) return "";
        int schemeEnd = url.indexOf("://");
        int start = schemeEnd >= 0 ? schemeEnd + 3 : 0;
        int end = url.length();
        for (char c : new char[]{'/', '?', '#'}) {
            int i = url.indexOf(c, start);
            if (i >= 0 && i < end) end = i;
        }
        String authority = url.substring(start, end);
        int at = authority.lastIndexOf('@');
        if (at >= 0) authority = authority.substring(at + 1);
        int colon = authority.indexOf(':');
        if (colon >= 0) authority = authority.substring(0, colon);
        return authority.toLowerCase(Locale.ROOT);
    }
}
