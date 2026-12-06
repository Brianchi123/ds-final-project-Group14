package com.example.search.config;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * §8.4 防止被濫用：每個 key（用戶端 IP）在滑動視窗內最多幾次請求。
 * 記憶體內實作，伺服器重啟就重新計算；只有一個執行個體，所以不需要 Redis 之類的共用儲存。
 */
public class RateLimiter {

    private final int limit;
    private final long windowMs;
    private final LongSupplier clock;
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();
    private long lastSweep;

    /**
     * @param limit    視窗內最多幾次
     * @param windowMs 視窗長度
     * @param clock    目前時間（毫秒）；測試時可以換成假時鐘
     */
    public RateLimiter(int limit, long windowMs, LongSupplier clock) {
        this.limit = limit;
        this.windowMs = windowMs;
        this.clock = clock;
    }

    /**
     * 記一次請求。
     *
     * @return 0 表示允許；大於 0 表示超過上限，值是還要等幾毫秒才能再送
     */
    public long tryAcquire(String key) {
        long now = clock.getAsLong();
        sweep(now);
        Deque<Long> q = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() >= windowMs) q.pollFirst();
            if (q.size() >= limit) return q.peekFirst() + windowMs - now;
            q.addLast(now);
            return 0;
        }
    }

    /** 每過一個視窗，清掉已經沒有近期請求的 key，避免很多不同 IP 讓記憶體一直長大。 */
    private void sweep(long now) {
        if (now - lastSweep < windowMs) return;
        lastSweep = now;
        for (Iterator<Map.Entry<String, Deque<Long>>> it = hits.entrySet().iterator(); it.hasNext(); ) {
            Deque<Long> q = it.next().getValue();
            synchronized (q) {
                if (q.isEmpty() || now - q.peekLast() >= windowMs) it.remove();
            }
        }
    }

    int trackedKeys() {
        return hits.size();
    }
}
