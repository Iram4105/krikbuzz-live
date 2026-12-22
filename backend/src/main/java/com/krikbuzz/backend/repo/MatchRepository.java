package com.krikbuzz.backend.repo;

import com.krikbuzz.backend.model.MatchDoc;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface MatchRepository extends MongoRepository<MatchDoc, String> {}
