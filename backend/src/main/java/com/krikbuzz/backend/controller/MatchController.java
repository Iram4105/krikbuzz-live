package com.krikbuzz.backend.controller;

import com.krikbuzz.backend.model.BallDoc;
import com.krikbuzz.backend.model.ChatDoc;
import com.krikbuzz.backend.model.MatchDoc;
import com.krikbuzz.backend.model.Prediction;
import com.krikbuzz.backend.repo.BallRepository;
import com.krikbuzz.backend.repo.ChatRepository;
import com.krikbuzz.backend.repo.MatchRepository;
import com.krikbuzz.backend.repo.PredictionRepository;
import com.krikbuzz.backend.service.AskService;
import com.krikbuzz.backend.service.BallSimulatorService;
import com.krikbuzz.backend.service.MatchHubService;
import com.krikbuzz.backend.service.MatchLock;
import com.krikbuzz.backend.service.ModerationService;
import com.krikbuzz.backend.service.PredictionService;
import com.krikbuzz.backend.service.RateLimiter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/matches")
public class MatchController {
    public record PredictionRequest(Integer innings, Integer over, String bucket) {}
    public record ChatRequest(String text) {}
    public record AskRequest(String question) {}

    private final MatchRepository matches;
    private final BallRepository balls;
    private final PredictionRepository predictionRepo;
    private final ChatRepository chats;
    private final BallSimulatorService simulator;
    private final PredictionService predictions;
    private final ModerationService moderation;
    private final RateLimiter limiter;
    private final AskService ask;
    private final MatchHubService hub;
    private final MatchLock lock;
    private final Auth auth;

    public MatchController(MatchRepository matches, BallRepository balls, PredictionRepository predictionRepo,
                           ChatRepository chats, BallSimulatorService simulator, PredictionService predictions,
                           ModerationService moderation, RateLimiter limiter, AskService ask, MatchHubService hub,
                           MatchLock lock, Auth auth) {
        this.matches = matches;
        this.balls = balls;
        this.predictionRepo = predictionRepo;
        this.chats = chats;
        this.simulator = simulator;
        this.predictions = predictions;
        this.moderation = moderation;
        this.limiter = limiter;
        this.ask = ask;
        this.hub = hub;
        this.lock = lock;
        this.auth = auth;
    }

    @GetMapping
    public List<Map<String, Object>> list() {
        return matches.findAll().stream().map(m -> {
            int legal = m.getLegalBalls();
            Map<String, Object> dto = new LinkedHashMap<>();
            dto.put("id", m.getId());
            dto.put("title", m.getTitle());
            dto.put("battingTeam", m.getBattingTeam());
            dto.put("bowlingTeam", m.getBowlingTeam());
            dto.put("status", m.getStatus());
            dto.put("innings", m.getInnings());
            dto.put("runs", m.getRuns());
            dto.put("wickets", m.getWickets());
            dto.put("overs", legal / 6 + "." + legal % 6);
            dto.put("runRate", legal == 0 ? 0.0 : Math.round(m.getRuns() * 600.0 / legal) / 100.0);
            dto.put("lastSeq", m.getLastSeq());
            return dto;
        }).toList();
    }

    @GetMapping("/{id}/balls")
    public Map<String, Object> getBalls(@PathVariable String id, @RequestParam(defaultValue = "0") long since) {
        return Map.of("balls", balls.findByMatchIdAndSeqGreaterThanOrderBySeqAsc(id, since));
    }

    @PostMapping("/{id}/simulate")
    public Map<String, Object> simulate(@PathVariable String id,
                                        @RequestHeader(value = "Authorization", required = false) String header) {
        auth.requireRole(header, "admin");
        BallDoc ball = simulator.simulateNextBall(id);
        return Map.of("seq", ball.getSeq(), "ball", ball);
    }

    @PostMapping("/{id}/predictions")
    public Prediction predict(@PathVariable String id, @RequestBody PredictionRequest body,
                              @RequestHeader(value = "Authorization", required = false) String header) {
        var caller = auth.requireRole(header, "fan");
        if (body.innings() == null || body.over() == null || body.over() < 0 || body.over() > 19
                || body.bucket() == null || !PredictionService.BUCKETS.contains(body.bucket())) {
            throw error(HttpStatus.BAD_REQUEST, "Need innings, over (0-19) and bucket 0-5, 6-10 or 11+");
        }
        find(id);
        // same lock as the bowler, so an over cannot start between the check and the insert
        return lock.withLock(id, () -> {
            MatchDoc m = find(id);
            int current = m.getLegalBalls() / 6;
            boolean inningsOver = m.getWickets() >= 10 || m.getLegalBalls() >= 120;
            // Only the next not-yet-started over is open for predictions.
            // At an over boundary the next over index is current; mid-over it is current + 1.
            int nextUnstartedOver = current + (m.getLegalBalls() % 6 == 0 ? 0 : 1);
            boolean thisInnings = body.innings() == m.getInnings() && !inningsOver
                && body.over() == nextUnstartedOver;
            boolean nextOpening = body.innings() == m.getInnings() + 1 && body.over() == 0;
            if (!(thisInnings || nextOpening)
                    || balls.existsByMatchIdAndInningsAndOverNum(id, body.innings(), body.over())) {
                throw error(HttpStatus.CONFLICT, "Predictions for that over are locked");
            }
            try {
                return predictionRepo.save(new Prediction(null, id, body.innings(), body.over(), caller.id(),
                    caller.name(), body.bucket(), false, 0, null));
            } catch (DuplicateKeyException e) {
                throw error(HttpStatus.CONFLICT, "You already predicted this over");
            }
        });
    }

    @GetMapping("/{id}/leaderboard")
    public Map<String, Object> leaderboard(@PathVariable String id) {
        return Map.of("leaderboard", predictions.leaderboard(id));
    }

    @GetMapping("/{id}/chat")
    public Map<String, Object> chatHistory(@PathVariable String id) {
        return Map.of("messages", chats.findTop50ByMatchIdOrderByAtDesc(id).reversed());
    }

    @PostMapping("/{id}/chat")
    public ChatDoc chat(@PathVariable String id, @RequestBody ChatRequest body,
                        @RequestHeader(value = "Authorization", required = false) String header) {
        var caller = auth.require(header);
        find(id);
        String text = body.text() == null ? "" : body.text().trim();
        if (text.isEmpty() || text.length() > 280) throw error(HttpStatus.BAD_REQUEST, "Message must be 1-280 characters");
        if (!limiter.allow(caller.id())) throw error(HttpStatus.TOO_MANY_REQUESTS, "Slow down: 5 messages per 10 seconds");
        if (moderation.isAbusive(text)) throw error(HttpStatus.UNPROCESSABLE_ENTITY, "Message blocked by moderation");
        ChatDoc saved = chats.save(new ChatDoc(null, id, caller.id(), caller.name(), text, System.currentTimeMillis()));
        hub.publish(id, Map.of("type", "chat", "message", saved));
        return saved;
    }

    @PostMapping("/{id}/ask")
    public Map<String, String> ask(@PathVariable String id, @RequestBody AskRequest body) {
        String q = body.question() == null ? "" : body.question().trim();
        if (q.isEmpty() || q.length() > 200) throw error(HttpStatus.BAD_REQUEST, "Question must be 1-200 characters");
        return Map.of("answer", ask.answer(find(id), q));
    }

    private MatchDoc find(String id) {
        return matches.findById(id).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Match not found"));
    }

    private static ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}
