package com.krikbuzz.backend.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.backend.ws.ClientConnection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/** Publishes every frame through Redis so all backend instances deliver it (G1). */
@Service
public class MatchHubService {
    public static final String CHANNEL = "krikbuzz:frames";
    private final Map<String, Set<ClientConnection>> rooms = new ConcurrentHashMap<>();
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;

    public MatchHubService(StringRedisTemplate redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    public void join(String matchId, ClientConnection c) {
        rooms.computeIfAbsent(matchId, k -> ConcurrentHashMap.newKeySet()).add(c);
    }

    public void leave(String matchId, ClientConnection c) {
        Set<ClientConnection> set = rooms.get(matchId);
        if (set != null) set.remove(c);
    }

    public boolean hasViewers(String matchId) {
        return !rooms.getOrDefault(matchId, Set.of()).isEmpty();
    }

    public void publish(String matchId, Map<String, Object> frame) {
        try {
            String payload = mapper.writeValueAsString(frame);
            try {
                redis.convertAndSend(CHANNEL, matchId + "\n" + payload);
            } catch (RuntimeException e) {
                LoggerFactory.getLogger(getClass()).warn("Redis publish failed, delivering locally", e);
                deliver(matchId, payload);
            }
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    public void onRedisMessage(String message) {
        int cut = message.indexOf('\n');
        if (cut > 0) deliver(message.substring(0, cut), message.substring(cut + 1));
    }

    private void deliver(String matchId, String json) {
        for (ClientConnection c : rooms.getOrDefault(matchId, Set.of())) {
            try { c.live(json); } catch (RuntimeException e) { leave(matchId, c); }
        }
    }
}
