package com.krikbuzz.backend.service;

import com.krikbuzz.backend.model.BallDoc;
import com.krikbuzz.backend.model.MatchDoc;
import com.krikbuzz.backend.repo.BallRepository;
import com.krikbuzz.backend.repo.MatchRepository;
import java.util.HashSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Repairs prediction scoring if the process stops after persisting the final
 * ball of an over but before PredictionService.scoreOver() finishes.
 *
 * All scoring is performed under the same per-match Redis lock used by the
 * simulator and prediction submission endpoint.
 */
@Service
public class PredictionRecoveryService {
    private static final Logger log = LoggerFactory.getLogger(PredictionRecoveryService.class);

    private record OverKey(int innings, int over) {}

    private final MatchRepository matches;
    private final BallRepository balls;
    private final PredictionService predictions;
    private final MatchLock lock;

    public PredictionRecoveryService(MatchRepository matches, BallRepository balls,
                                     PredictionService predictions, MatchLock lock) {
        this.matches = matches;
        this.balls = balls;
        this.predictions = predictions;
        this.lock = lock;
    }

    @Scheduled(
        fixedDelayString = "${app.predictions.recovery-delay-ms:10000}",
        initialDelayString = "${app.predictions.recovery-initial-delay-ms:10000}"
    )
    public void recoverCompletedOvers() {
        for (MatchDoc match : matches.findAll()) {
            try {
                recoverMatch(match.getId());
            } catch (Exception e) {
                // One busy or unhealthy match must not prevent recovery of others.
                log.warn("Prediction recovery failed for match {}: {}", match.getId(), e.getMessage());
            }
        }
    }

    void recoverMatch(String matchId) {
        Set<OverKey> completed = new HashSet<>();
        for (MatchDoc match : matches.findAll()) {
            if (!matchId.equals(match.getId())) continue;
            // Match documents identify the match; innings are discovered from
            // persisted balls so a crash before updating the match document is safe.
            for (int innings = 1; innings <= Math.max(match.getInnings(), 1) + 2; innings++) {
                for (BallDoc ball : balls.findByMatchIdAndInningsOrderBySeqAsc(matchId, innings)) {
                    boolean overComplete = ball.isLegal() && ball.getBallInOver() == 6;
                    boolean inningsComplete = ball.getTotalWickets() >= 10 || ball.getTotalLegal() >= 120;
                    if (overComplete || inningsComplete) {
                        completed.add(new OverKey(innings, ball.getOverNum()));
                    }
                }
            }
        }

        for (OverKey over : completed) {
            lock.withLock(matchId, () -> {
                predictions.scoreOver(matchId, over.innings(), over.over());
                return null;
            });
        }
    }
}
