package com.krikbuzz.backend.service;

import com.krikbuzz.backend.model.BallDoc;
import com.krikbuzz.backend.model.Prediction;
import com.krikbuzz.backend.repo.BallRepository;
import com.krikbuzz.backend.repo.PredictionRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class PredictionService {
    public static final List<String> BUCKETS = List.of("0-5", "6-10", "11+");
    private final PredictionRepository predictions;
    private final BallRepository balls;
    private final MatchHubService hub;

    public PredictionService(PredictionRepository predictions, BallRepository balls, MatchHubService hub) {
        this.predictions = predictions;
        this.balls = balls;
        this.hub = hub;
    }

    public static int points(String bucket, int runs) {
        if (!BUCKETS.contains(bucket)) throw new IllegalArgumentException("Unknown prediction bucket");
        if (runs < 0) throw new IllegalArgumentException("Runs cannot be negative");
        int actual = runs <= 5 ? 0 : runs <= 10 ? 1 : 2;
        int diff = Math.abs(BUCKETS.indexOf(bucket) - actual);
        return diff == 0 ? 10 : diff == 1 ? 3 : 0;
    }

    public void scoreOver(String matchId, int innings, int over) {
        var open = predictions.findByMatchIdAndInningsAndOverNumAndScored(matchId, innings, over, false);
        if (open.isEmpty()) return;
        int runs = balls.findByMatchIdAndInningsOrderBySeqAsc(matchId, innings).stream()
            .filter(b -> b.getOverNum() == over).mapToInt(b -> b.getRuns() + b.getExtras()).sum();
        predictions.saveAll(open.stream().map(p -> new Prediction(p.id(), p.matchId(), p.innings(), p.overNum(),
            p.userId(), p.userName(), p.bucket(), true, points(p.bucket(), runs), runs)).toList());
        hub.publish(matchId, Map.of("type", "leaderboard", "leaderboard", leaderboard(matchId)));
    }

    public List<Map<String, Object>> leaderboard(String matchId) {
        var byUser = predictions.findByMatchIdAndScored(matchId, true).stream()
            .collect(Collectors.groupingBy(Prediction::userId));
        var rows = new ArrayList<Map<String, Object>>();
        byUser.forEach((userId, list) -> rows.add(Map.of(
            "userId", userId,
            "name", list.get(0).userName(),
            "points", list.stream().mapToInt(Prediction::points).sum(),
            "predictions", list.size())));
        rows.sort(Comparator.comparingInt((Map<String, Object> r) -> (int) r.get("points")).reversed()
            .thenComparing(r -> (String) r.get("name")));
        return rows.stream().limit(50).toList();
    }
}
