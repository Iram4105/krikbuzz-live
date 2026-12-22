package com.krikbuzz.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.backend.model.BallDoc;
import com.krikbuzz.backend.model.MatchDoc;
import com.krikbuzz.backend.repo.BallRepository;
import com.krikbuzz.backend.repo.MatchRepository;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class BallSimulatorService {
    private static final String[] EVENTS = {"DOT", "1", "2", "4", "6", "WD", "W"};
    private final MatchRepository matches;
    private final BallRepository balls;
    private final MatchHubService hub;
    private final ObjectMapper mapper = new ObjectMapper();

    public BallSimulatorService(MatchRepository matches, BallRepository balls, MatchHubService hub) {
        this.matches = matches;
        this.balls = balls;
        this.hub = hub;
    }

    @Scheduled(fixedDelay = 3000, initialDelay = 2000)
    public void tickDemo() {
        try {
            simulateNextBall("demo");
        } catch (Exception ignored) {}
    }

    public BallDoc simulateNextBall(String matchId) {
        MatchDoc match = matches.findById(matchId).orElseGet(() -> {
            MatchDoc m = new MatchDoc();
            m.setId(matchId);
            m.setTitle("India XI vs Australia XI ^(Demo^)");
            m.setBattingTeam("India XI");
            m.setBowlingTeam("Australia XI");
            m.setInnings(1);
            m.setStatus("live");
            return m;
        });

        if (match.getWickets() >= 10 || match.getLegalBalls() >= 120) {
            match.setInnings(match.getInnings() == 1 ? 2 : 1);
            match.setLegalBalls(0);
            match.setCurrentOver(0);
            match.setRuns(0);
            match.setWickets(0);
        }

        String ev = EVENTS[ThreadLocalRandom.current().nextInt(EVENTS.length)];
        boolean legal = !"WD".equals(ev);
        boolean wicket = "W".equals(ev);
        int runs = switch (ev) {
            case "1" -> 1;
            case "2" -> 2;
            case "4" -> 4;
            case "6" -> 6;
            default -> 0;
        };
        int extras = "WD".equals(ev) ? 1 : 0;

        long nextSeq = match.getLastSeq() + 1;
        int ballInOver = legal ? (match.getLegalBalls() %% 6) + 1 : (match.getLegalBalls() %% 6);
        int overNum = match.getLegalBalls() / 6;

        BallDoc ball = new BallDoc();
        ball.setMatchId(matchId);
        ball.setSeq(nextSeq);
        ball.setInnings(match.getInnings());
        ball.setOverNum(overNum);
        ball.setBallInOver(ballInOver);
        ball.setLegal(legal);
        ball.setRuns(runs);
        ball.setExtras(extras);
        ball.setWicket(wicket);
        ball.setStriker("Batter " + ((nextSeq %% 5) + 1));
        ball.setBowler("Bowler " + ((nextSeq %% 4) + 1));
        ball.setEventLabel(ev);
        ball.setCommentary(ball.getStriker() + " vs " + ball.getBowler() + ": " + ev);

        balls.save(ball);

        match.setLastSeq(nextSeq);
        match.setRuns(match.getRuns() + runs + extras);
        if (wicket) match.setWickets(match.getWickets() + 1);
        if (legal) {
            match.setLegalBalls(match.getLegalBalls() + 1);
            match.setCurrentOver(match.getLegalBalls() / 6);
        }
        matches.save(match);

        try {
            String json = mapper.writeValueAsString(Map.of("type", "ball", "seq", nextSeq, "ball", ball));
            hub.broadcastLocal(matchId, json);
        } catch (Exception ignored) {}

        return ball;
    }
}
