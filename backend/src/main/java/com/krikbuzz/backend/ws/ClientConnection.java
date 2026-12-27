package com.krikbuzz.backend.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.backend.model.BallDoc;
import com.krikbuzz.backend.repo.BallRepository;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

/** One socket. Guarantees ball frames go out once each, in ascending seq order. */
public class ClientConnection {
    private final WebSocketSession session;
    private final String matchId;
    private final BallRepository balls;
    private final ObjectMapper mapper;
    private final List<String> buffer = new ArrayList<>();
    private long lastSent;
    private boolean replaying = true;

    ClientConnection(WebSocketSession session, String matchId, long since, BallRepository balls, ObjectMapper mapper) {
        this.session = session;
        this.matchId = matchId;
        this.lastSent = since;
        this.balls = balls;
        this.mapper = mapper;
    }

    /** Called once, after this connection is already registered for live frames. */
    void replay() {
        sendMissed(); // not synchronized: live frames are buffered meanwhile
        synchronized (this) {
            replaying = false;
            buffer.forEach(this::deliver);
            buffer.clear();
        }
    }

    public synchronized void live(String json) {
        if (replaying) buffer.add(json);
        else deliver(json);
    }

    private void deliver(String json) {
        try {
            var node = mapper.readTree(json);
            if ("ball".equals(node.path("type").asText())) {
                long seq = node.path("seq").asLong();
                if (seq <= lastSent) return;
                if (seq > lastSent + 1) sendMissed(); // fill a gap from the database first
                if (seq <= lastSent) return;
                lastSent = seq;
            }
            send(json);
        } catch (IOException e) {
            close();
        }
    }

    private void sendMissed() {
        try {
            List<BallDoc> page;
            do {
                page = balls.findTop500ByMatchIdAndSeqGreaterThanOrderBySeqAsc(matchId, lastSent);
                for (BallDoc b : page) {
                    send(mapper.writeValueAsString(Map.of("type", "ball", "seq", b.getSeq(), "ball", b)));
                    lastSent = b.getSeq();
                }
            } while (page.size() == 500 && session.isOpen());
        } catch (IOException e) {
            close();
        }
    }

    private void send(String json) throws IOException {
        if (session.isOpen()) session.sendMessage(new TextMessage(json));
    }

    private void close() {
        try { session.close(); } catch (IOException ignored) {}
    }
}
