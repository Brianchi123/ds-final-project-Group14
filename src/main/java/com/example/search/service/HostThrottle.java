package com.example.search.service;

import com.example.search.core.ScoreConfig;
import com.example.search.core.UrlNormalizer;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

/**
 * 對同一個網站的連線節流（整個程式共用）：同時最多 {@link ScoreConfig#MAX_CONCURRENT_PER_HOST} 個連線，
 * 兩次請求之間至少間隔 {@link ScoreConfig#PER_HOST_MIN_INTERVAL_MS}。
 * 只用在真正連網的時候，讀快取不受影響。被回 403、429 時不重試；
 * 回 429 時，這個網站暫停 {@link ScoreConfig#HOST_COOLDOWN_AFTER_429_MS}，期間的請求直接失敗。
 */
final class HostThrottle {

    private static final class Slot {
        final Semaphore permits = new Semaphore(ScoreConfig.MAX_CONCURRENT_PER_HOST);
        long lastStart;   // 由 permits 保護
        volatile long cooldownUntil;
    }

    /** 網站在冷卻期間，請求不送出、直接失敗。 */
    static final class CoolingDownException extends java.io.IOException {
        CoolingDownException() {
            super("HTTP 429 後暫停讀取此網站");
        }
    }

    private static final Map<String, Slot> SLOTS = new ConcurrentHashMap<>();

    private HostThrottle() {
    }

    interface Fetch<T, E extends Exception> {
        T run() throws E;
    }

    static <T, E extends Exception> T run(String url, Fetch<T, E> fetch) throws E, InterruptedException {
        Slot slot = SLOTS.computeIfAbsent(UrlNormalizer.host(url), h -> new Slot());
        slot.permits.acquire();
        try {
            if (System.currentTimeMillis() < slot.cooldownUntil) throw sneaky(new CoolingDownException());
            synchronized (slot) {
                long wait = slot.lastStart + ScoreConfig.PER_HOST_MIN_INTERVAL_MS - System.currentTimeMillis();
                if (wait > 0) Thread.sleep(wait);
                slot.lastStart = System.currentTimeMillis();
            }
            try {
                return fetch.run();
            } catch (Exception e) {
                if (e instanceof org.jsoup.HttpStatusException h && h.getStatusCode() == 429) {
                    slot.cooldownUntil = System.currentTimeMillis() + ScoreConfig.HOST_COOLDOWN_AFTER_429_MS;
                }
                throw e;
            }
        } finally {
            slot.permits.release();
        }
    }

    @SuppressWarnings("unchecked")
    private static <E extends Exception> E sneaky(Exception e) throws E {
        throw (E) e;
    }
}
