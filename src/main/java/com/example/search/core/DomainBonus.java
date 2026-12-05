package com.example.search.core;

import com.example.search.core.ScoreConfig;

import java.util.Locale;

/** §6.6 網域加分（只算 root）。 */
public final class DomainBonus {

    private DomainBonus() {
    }

    public static double of(String url) {
        if (url == null) return 0;
        String host = UrlNormalizer.host(url);
        if (isJobPlatform(host)) return ScoreConfig.BONUS_JOB_PLATFORM;

        String lower = url.toLowerCase(Locale.ROOT);
        for (String token : ScoreConfig.CAREER_URL_TOKENS) {
            if (lower.contains(token)) return ScoreConfig.BONUS_CAREER_DOMAIN;
        }
        return 0;
    }

    public static boolean isJobPlatform(String host) {
        if (host == null || host.isEmpty()) return false;
        for (String p : ScoreConfig.JOB_PLATFORM_HOSTS) {
            if (host.equals(p) || host.endsWith("." + p)) return true;
        }
        return false;
    }
}
