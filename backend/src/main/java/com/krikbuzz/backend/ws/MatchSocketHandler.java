package com.krikbuzz.backend.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.backend.repo.BallRepository;
import com.krikbuzz.backend.repo.MatchRepository;
import com.krikbuzz.backend.service.MatchHubService;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class MatchSocketHandler extends TextWebSocketHandler {
    private final MatchHubService hub;
    private final BallRepository balls;
    private final MatchRepository matches;
    private final ObjectMapper mapper;

    public MatchSocketHandler(MatchHubService hub, BallRepository balls, MatchRepository matches, ObjectMapper mapper) {
        this.hub = hub;
        this.balls = balls;
        this.matches = matches;
        this.mapper = mapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws IOException {
        var params = UriComponentsBuilder.fromUri(session.getUri()).build().getQueryParams();
        String matchId = params.getFirst("matchId");
        if (matchId == null || matchId.isBlank()) {
            session.close(CloseStatus.BAD_DATA);
            return;
        }
        long since;
        try {
            since = Math.max(0, Long.parseLong(params.getFirst("since") == null ? "0" : params.getFirst("since")));
        } catch (NumberFormatException e) {
            session.close(CloseStatus.BAD_DATA);
            return;
        }
        // A client ahead of the server (database reset) would otherwise never receive anything.
        long latest = matches.findById(matchId).map(m -> m.getLastSeq()).orElse(0L);
        var safe = new ConcurrentWebSocketSessionDecorator(session, 5000, 512 * 1024);
        var connection = new ClientConnection(safe, matchId, Math.min(since, latest), balls, mapper);
        session.getAttributes().put("matchId", matchId);
        session.getAttributes().put("connection", connection);
        hub.join(matchId, connection);
        connection.replay();
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Object c = session.getAttributes().get("connection");
        if (c != null) hub.leave((String) session.getAttributes().get("matchId"), (ClientConnection) c);
    }
}
