package com.krikbuzz.backend.service;

import com.krikbuzz.backend.model.BallDoc;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

/** Every ball is saved with template text first; the LLM line replaces it later if it arrives. */
@Service
public class CommentaryService {
    private static final Pattern DIGIT = Pattern.compile("\\d");
    private final LlmClient llm;
    private final MongoTemplate mongo;
    private final MatchHubService hub;
    private final ThreadPoolExecutor pool = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(10), new ThreadPoolExecutor.DiscardOldestPolicy());

    public CommentaryService(LlmClient llm, MongoTemplate mongo, MatchHubService hub) {
        this.llm = llm;
        this.mongo = mongo;
        this.hub = hub;
    }

    public static String fallback(BallDoc b) {
        String what = switch (b.getEventLabel()) {
            case "DOT" -> "no run";
            case "1" -> "a single";
            case "2" -> "two runs";
            case "4" -> "FOUR!";
            case "6" -> "SIX!";
            case "WD" -> "wide";
            default -> "OUT!";
        };
        return b.getBowler() + " to " + b.getStriker() + ": " + what;
    }

    public void generateAsync(BallDoc ball) {
        if (!llm.enabled() || !hub.hasViewers(ball.getMatchId())) return; // saves free-tier quota
        pool.execute(() -> llm.complete(
                "Write one lively cricket commentary sentence under 20 words. Do not use any digits, scores or statistics. "
                    + "Do not invent names or events.",
                fallback(ball))
            // reject lines containing numbers: the model has no stats to quote
            .filter(line -> line.length() <= 200 && !DIGIT.matcher(line.replace(ball.getStriker(), "")
                .replace(ball.getBowler(), "")).find())
            .ifPresent(line -> {
                mongo.updateFirst(Query.query(Criteria.where("matchId").is(ball.getMatchId()).and("seq").is(ball.getSeq())),
                    Update.update("commentary", line), BallDoc.class);
                hub.publish(ball.getMatchId(), Map.of("type", "commentary", "seq", ball.getSeq(), "commentary", line));
            }));
    }
}
