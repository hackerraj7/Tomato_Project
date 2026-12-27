package com.tomato.auth.security;

import com.tomato.common.exception.AppException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe sliding-window rate limiter for authentication endpoints.
 * Phase 2 runs in-memory for single-node development; Phase 12 can swap to Redis-backed limits.
 */
@Service
public class RateLimitService {

    private final Map<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    public void checkLimit(String bucketKey, int maxRequests, long windowSeconds) {
        long nowMs = Instant.now().toEpochMilli();
        long cutoffMs = nowMs - (windowSeconds * 1000L);

        Deque<Long> timestamps = buckets.computeIfAbsent(bucketKey, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst() < cutoffMs) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequests) {
                throw new AppException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "RATE_LIMIT_EXCEEDED",
                        "Too many requests. Please wait a moment and try again."
                );
            }
            timestamps.addLast(nowMs);
        }
    }

    public void clearAll() {
        buckets.clear();
    }
}
