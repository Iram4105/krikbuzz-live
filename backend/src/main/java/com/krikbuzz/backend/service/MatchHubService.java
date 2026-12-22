package com.krikbuzz.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

@Service
public class MatchHubService {
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, Set<WebSocketSession>> rooms = new ConcurrentHashMap<>();
    private final Map<String, java.util.List<String>> pendingBuffers = new ConcurrentHashMap<>();
    private final Set<String> replayingSessions = new CopyOnWriteArraySet<>();

    public void join(String matchId, WebSocketSession session) {
        rooms.computeIfAbsent(matchId, k -> new CopyOnWriteArraySet<>()).add(session);
        replayingSessions.add(session.getId());
    }

    public void leave(String matchId, WebSocketSession session) {
        Set<WebSocketSession> set = rooms.get(matchId);
        if (set != null) set.remove(session);
        replayingSessions.remove(session.getId());
        pendingBuffers.remove(session.getId());
    }

    public void sendDirect(WebSocketSession session, Map<String, Object> payload) {
        if (!session.isOpen()) return;
        try {
            session.sendMessage(new TextMessage(mapper.writeValueAsString(payload)));
        } catch (IOException ignored) {}
    }

    public void finishReplayAndFlush(WebSocketSession session) {
        replayingSessions.remove(session.getId());
        java.util.List<String> queued = pendingBuffers.remove(session.getId());
        if (queued == null) return;
        for (String json : queued) {
            if (session.isOpen()) {
                try { session.sendMessage(new TextMessage(json)); } catch (IOException ignored) {}
            }
        }
    }

    public void broadcastLocal(String matchId, String rawJson) {
        Set<WebSocketSession> set = rooms.get(matchId);
        if (set == null) return;
        for (WebSocketSession session : set) {
            if (!session.isOpen()) continue;
            if (replayingSessions.contains(session.getId())) {
                pendingBuffers.computeIfAbsent(session.getId(), k -> new java.util.concurrent.CopyOnWriteArrayList<>()).add(rawJson);
                continue;
            }
            try { session.sendMessage(new TextMessage(rawJson)); } catch (IOException ignored) {}
        }
    }
}
