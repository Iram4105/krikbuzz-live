package com.krikbuzz.backend.controller;

import com.krikbuzz.backend.model.BallDoc;
import com.krikbuzz.backend.model.MatchDoc;
import com.krikbuzz.backend.repo.BallRepository;
import com.krikbuzz.backend.repo.MatchRepository;
import com.krikbuzz.backend.service.BallSimulatorService;
import com.krikbuzz.backend.service.JwtService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/matches")
public class MatchController {
    private final MatchRepository matches;
    private final BallRepository balls;
    private final BallSimulatorService simulator;
    private final JwtService jwt;

    public MatchController(MatchRepository matches, BallRepository balls, BallSimulatorService simulator, JwtService jwt) {
        this.matches = matches;
        this.balls = balls;
        this.simulator = simulator;
        this.jwt = jwt;
    }

    @GetMapping
        return matches.findAll().stream().map(m -> {
            int legal = m.getLegalBalls();
            String overs = (legal / 6) + "." + (legal %% 6);
            double rr = legal == 0 ? 0.0 : Math.round((m.getRuns() * 6.0 / legal) * 100.0) / 100.0;
            Map<String, Object> dto = new LinkedHashMap<>();
            dto.put("id", m.getId());
            dto.put("title", m.getTitle());
            dto.put("innings", m.getInnings());
            dto.put("runs", m.getRuns());
            dto.put("wickets", m.getWickets());
            dto.put("overs", overs);
            dto.put("runRate", rr);
            dto.put("lastSeq", m.getLastSeq());
            return dto;
        }).toList();
    }

    @GetMapping("/{id}/balls")
    public Map<String, Object> getBalls(@PathVariable String id, @RequestParam(defaultValue = "0") long since) {
        List<BallDoc> list = balls.findByMatchIdAndSeqGreaterThanOrderBySeqAsc(id, since);
        return Map.of("balls", list);
    }

    @PostMapping("/{id}/simulate")
    public ResponseEntity<Object> simulate(@PathVariable String id, @RequestHeader(value = "Authorization", required = false) String auth) {
        if (auth == null || !auth.startsWith("Bearer ")) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Missing bearer token"));
        }
        Map<String, Object> claims = jwt.parseAndVerify(auth.substring(7));
        if (claims == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Invalid token"));
        }
        if (!"admin".equals(claims.get("role"))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Admin role required"));
        }
        BallDoc ball = simulator.simulateNextBall(id);
        return ResponseEntity.ok(Map.of("seq", ball.getSeq(), "ball", ball));
    }
}
