package ru.campus.portal.controller;

import java.time.Clock;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

// Single-instance fixed windows. Count attempts before BCrypt, including concurrent requests.
final class LoginLimiter {
    private final Map<String, Integer> counters = new HashMap<>();
    private final Clock clock;
    private long nextReset;

    LoginLimiter() { this(Clock.systemUTC()); }
    LoginLimiter(Clock clock) { this.clock = clock; }

    synchronized boolean allow(String address, String username) {
        long now = clock.millis();
        if (now >= nextReset) {
            counters.clear();
            nextReset = now + 60_000;
        }
        String source = "ip:" + address;
        String account = "user:" + username.trim().toLowerCase(Locale.ROOT);
        if (counters.size() >= 20_000 || counters.getOrDefault(source, 0) >= 30
                || counters.getOrDefault(account, 0) >= 5) return false;
        counters.merge(source, 1, Integer::sum);
        counters.merge(account, 1, Integer::sum);
        return true;
    }
}
