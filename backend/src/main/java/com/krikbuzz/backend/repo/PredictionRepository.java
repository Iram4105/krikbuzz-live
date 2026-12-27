package com.krikbuzz.backend.repo;

import com.krikbuzz.backend.model.Prediction;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface PredictionRepository extends MongoRepository<Prediction, String> {
    List<Prediction> findByMatchIdAndScored(String matchId, boolean scored);
    List<Prediction> findByMatchIdAndInningsAndOverNumAndScored(String matchId, int innings, int overNum, boolean scored);
}
