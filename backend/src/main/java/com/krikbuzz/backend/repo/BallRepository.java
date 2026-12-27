package com.krikbuzz.backend.repo;

import com.krikbuzz.backend.model.BallDoc;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface BallRepository extends MongoRepository<BallDoc, String> {
    List<BallDoc> findByMatchIdAndSeqGreaterThanOrderBySeqAsc(String matchId, long seq);
    List<BallDoc> findTop500ByMatchIdAndSeqGreaterThanOrderBySeqAsc(String matchId, long seq);
    java.util.Optional<BallDoc> findTopByMatchIdOrderBySeqDesc(String matchId);
    List<BallDoc> findByMatchIdAndInningsOrderBySeqAsc(String matchId, int innings);
    boolean existsByMatchIdAndInningsAndOverNum(String matchId, int innings, int overNum);
}
