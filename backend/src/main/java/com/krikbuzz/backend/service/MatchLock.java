package com.krikbuzz.backend.service;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

/** Per-match Redis lock: orders ball writes and prediction submits across instances. */
@Service
public class MatchLock {
    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>(
        "if redis.call('get',KEYS[1])==ARGV[1] then return redis.call('del',KEYS[1]) end return 0", Long.class);
    private final StringRedisTemplate redis;

    public MatchLock(StringRedisTemplate redis) { this.redis = redis; }

    public <T> T withLock(String matchId, Supplier<T> work) {
        String key = "lock:match:" + matchId;
        String token = UUID.randomUUID().toString();
        for (int i = 0; i < 200; i++) {
            if (Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, token, Duration.ofSeconds(10)))) {
                try {
                    return work.get();
                } finally {
                    redis.execute(RELEASE, List.of(key), token);
                }
            }
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw new IllegalStateException("Match is busy, try again");
    }
}
