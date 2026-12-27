package com.krikbuzz.backend.service;

import java.util.List;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

/** Sliding window: at most 5 messages in any 10 seconds, shared by all instances. */
@Service
public class RateLimiter {
    private static final DefaultRedisScript<Long> SCRIPT = new DefaultRedisScript<>("""
        local t = redis.call('TIME')
        local now = t[1] * 1000 + math.floor(t[2] / 1000)
        redis.call('ZREMRANGEBYSCORE', KEYS[1], 0, now - 10000)
        if redis.call('ZCARD', KEYS[1]) >= 5 then return 0 end
        redis.call('ZADD', KEYS[1], now, ARGV[1])
        redis.call('PEXPIRE', KEYS[1], 10000)
        return 1
        """, Long.class);
    private final StringRedisTemplate redis;

    public RateLimiter(StringRedisTemplate redis) { this.redis = redis; }

    public boolean allow(String userId) {
        return Long.valueOf(1).equals(redis.execute(SCRIPT, List.of("rate:chat:" + userId), UUID.randomUUID().toString()));
    }
}
