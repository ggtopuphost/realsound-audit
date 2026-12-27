package com.realsound.ultimate;

import java.util.*;

public final class RateLimiter {
    private final long interval;
    private final Map<UUID, Long> last = new HashMap<>();
    public RateLimiter(long intervalMillis) { interval = intervalMillis; }
    public synchronized boolean tryAcquire(UUID who, long now) {
        Long t = last.get(who);
        if (t != null && now - t < interval) return false;
        last.put(who, now); return true;
    }
    public synchronized void forget(UUID who) { last.remove(who); }
}
