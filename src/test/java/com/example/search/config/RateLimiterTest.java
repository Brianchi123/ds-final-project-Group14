package com.example.search.config;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class RateLimiterTest {

    @Test
    void allowsUpToLimitInSlidingWindow() {
        AtomicLong now = new AtomicLong(0);
        RateLimiter rl = new RateLimiter(5, 60_000, now::get);
        for (int i = 0; i < 5; i++) {
            now.set(i * 1000L);
            assertEquals(0, rl.tryAcquire("1.1.1.1"), "第 " + (i + 1) + " 次應該允許");
        }
        now.set(10_000);
        assertEquals(50_000, rl.tryAcquire("1.1.1.1"));   // 最早的一次在 0 秒，60 秒時才過期
        assertEquals(0, rl.tryAcquire("2.2.2.2"));        // 不同 IP 各自計算

        now.set(60_000);
        assertEquals(0, rl.tryAcquire("1.1.1.1"));        // 0 秒那次過期，空出一個名額
        assertTrue(rl.tryAcquire("1.1.1.1") > 0);
    }

    @Test
    void rejectedRequestsDoNotCount() {
        AtomicLong now = new AtomicLong(0);
        RateLimiter rl = new RateLimiter(1, 60_000, now::get);
        assertEquals(0, rl.tryAcquire("a"));
        now.set(30_000);
        assertTrue(rl.tryAcquire("a") > 0);
        now.set(60_000);
        assertEquals(0, rl.tryAcquire("a"));   // 被拒絕的那次不會延長等待
    }

    @Test
    void forgetsIdleClients() {
        AtomicLong now = new AtomicLong(0);
        RateLimiter rl = new RateLimiter(5, 60_000, now::get);
        for (int i = 0; i < 100; i++) rl.tryAcquire("ip" + i);
        assertEquals(100, rl.trackedKeys());
        now.set(120_000);
        rl.tryAcquire("new");
        assertEquals(1, rl.trackedKeys());
    }
}
