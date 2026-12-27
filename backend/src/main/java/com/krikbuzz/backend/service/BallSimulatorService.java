package com.krikbuzz.backend.service;

import com.krikbuzz.backend.model.BallDoc;
import com.krikbuzz.backend.model.MatchDoc;
import com.krikbuzz.backend.repo.BallRepository;
import com.krikbuzz.backend.repo.MatchRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class BallSimulatorService {
    private static final Logger log = LoggerFactory.getLogger(BallSimulatorService.class);
    // weighted: repeated entries are more likely
    private static final String[] EVENTS = {
        "DOT", "DOT", "DOT", "DOT", "DOT", "DOT", "1", "1", "1", "1", "1", "1", "2", "2", "4", "4", "6", "WD", "W"};
    private final MatchRepository matches;
    private final BallRepository balls;
    private final MatchHubService hub;
    private final MatchLock lock;
    private final PredictionService predictions;
    private final CommentaryService commentary;
    private final StringRedisTemplate redis;

    public BallSimulatorService(MatchRepository matches, BallRepository balls, MatchHubService hub, MatchLock lock,
                                PredictionService predictions, CommentaryService commentary, StringRedisTemplate redis) {
        this.matches = matches;
        this.balls = balls;
        this.hub = hub;
        this.lock = lock;
        this.predictions = predictions;
        this.commentary = commentary;
        this.redis = redis;
    }

    @Scheduled(fixedRate = 2500, initialDelay = 2000)
    public void tickDemo() {
        try {
            // only one instance bowls in each tick window
            if (Boolean.TRUE.equals(redis.opsForValue().setIfAbsent("tick:demo", "1", Duration.ofMillis(2000)))) {
                simulateNextBall("demo");
            }
        } catch (Exception e) {
            log.warn("Demo tick failed: {}", e.getMessage());
        }
    }

    public BallDoc simulateNextBall(String matchId) {
        BallDoc ball = lock.withLock(matchId, () -> bowl(matchId));
        commentary.generateAsync(ball);
        return ball;
    }

    private BallDoc bowl(String matchId) {
        MatchDoc match = matches.findById(matchId).orElseGet(() -> newMatch(matchId));
        balls.findTopByMatchIdOrderBySeqDesc(matchId).ifPresent(last -> repair(match, last));

        // Innings numbers only go up, so predictions from earlier loops never collide.
        if (match.getWickets() >= 10 || match.getLegalBalls() >= 120) {
            match.setInnings(match.getInnings() + 1);
            match.setLegalBalls(0);
            match.setCurrentOver(0);
            match.setRuns(0);
            match.setWickets(0);
            match.setStrikerNo(1);
            match.setNonStrikerNo(2);
            boolean indiaBats = match.getInnings() % 2 == 1;
            match.setBattingTeam(indiaBats ? "India XI" : "Australia XI");
            match.setBowlingTeam(indiaBats ? "Australia XI" : "India XI");
        }

        String ev = EVENTS[ThreadLocalRandom.current().nextInt(EVENTS.length)];
        boolean legal = !ev.equals("WD");
        boolean wicket = ev.equals("W");
        int runs = switch (ev) { case "1" -> 1; case "2" -> 2; case "4" -> 4; case "6" -> 6; default -> 0; };
        int extras = legal ? 0 : 1;
        int over = match.getLegalBalls() / 6;

        BallDoc ball = new BallDoc();
        ball.setMatchId(matchId);
        ball.setSeq(match.getLastSeq() + 1);
        ball.setInnings(match.getInnings());
        ball.setOverNum(over);
        ball.setBallInOver(match.getLegalBalls() % 6 + (legal ? 1 : 0));
        ball.setLegal(legal);
        ball.setRuns(runs);
        ball.setExtras(extras);
        ball.setWicket(wicket);
        ball.setStriker("Batter " + match.getStrikerNo());
        ball.setBowler("Bowler " + (over % 5 + 1));
        ball.setEventLabel(ev);
        ball.setCommentary(CommentaryService.fallback(ball));
        if (matchId.equals("demo")) ball.setExpireAt(Instant.now().plus(Duration.ofHours(24)));

        match.setRuns(match.getRuns() + runs + extras);
        if (legal) match.setLegalBalls(match.getLegalBalls() + 1);
        if (wicket) {
            match.setWickets(match.getWickets() + 1);
            match.setStrikerNo(Math.min(11, match.getWickets() + 2));
        }
        boolean overDone = legal && match.getLegalBalls() % 6 == 0;
        if ((runs % 2 == 1) != overDone) {
            int s = match.getStrikerNo();
            match.setStrikerNo(match.getNonStrikerNo());
            match.setNonStrikerNo(s);
        }
        match.setCurrentOver(match.getLegalBalls() / 6);
        match.setLastSeq(ball.getSeq());
        ball.setTotals(match.getRuns(), match.getWickets(), match.getLegalBalls());

        balls.save(ball);
        matches.save(match);
        hub.publish(matchId, Map.of("type", "ball", "seq", ball.getSeq(), "ball", ball));
        if (overDone || match.getWickets() >= 10) predictions.scoreOver(matchId, ball.getInnings(), over);
        return ball;
    }

    /** If a crash happened between saving a ball and the match, rebuild the scoreboard from the ball. */
    private void repair(MatchDoc m, BallDoc last) {
        if (last.getSeq() <= m.getLastSeq()) return;
        m.setLastSeq(last.getSeq());
        m.setInnings(last.getInnings());
        m.setRuns(last.getTotalRuns());
        m.setWickets(last.getTotalWickets());
        m.setLegalBalls(last.getTotalLegal());
        m.setCurrentOver(last.getTotalLegal() / 6);
    }

    private MatchDoc newMatch(String id) {
        MatchDoc m = new MatchDoc();
        m.setId(id);
        m.setTitle(id.equals("demo") ? "India XI vs Australia XI (Demo)" : "Match " + id);
        m.setBattingTeam("India XI");
        m.setBowlingTeam("Australia XI");
        m.setInnings(1);
        m.setStatus("live");
        return m;
    }
}
