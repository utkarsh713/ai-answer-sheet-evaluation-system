package com.promote.security;

import com.promote.common.ApiException;
import com.promote.config.PromoteProperties;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Simple in-memory limiter: N login attempts per window per (client address, email). Per-process only. */
@Component
public class LoginRateLimiter {
    private final int limit;
    private final long windowMillis;
    private final Map<String, Deque<Long>> hits = new HashMap<>();

    public LoginRateLimiter(PromoteProperties props) {
        this.limit = props.loginRateLimit();
        this.windowMillis = props.loginRateWindowSeconds() * 1000L;
    }

    public synchronized void check(String clientAddress, String email) {
        long now = System.currentTimeMillis();
        Deque<Long> q = hits.computeIfAbsent(clientAddress + "|" + email.toLowerCase(), k -> new ArrayDeque<>());
        while (!q.isEmpty() && now - q.peekFirst() > windowMillis) q.pollFirst();
        if (q.size() >= limit) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many login attempts. Try again later.");
        q.addLast(now);
    }

    public synchronized void reset() { hits.clear(); }
}
