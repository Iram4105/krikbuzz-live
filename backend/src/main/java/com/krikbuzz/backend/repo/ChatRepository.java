package com.krikbuzz.backend.repo;

import com.krikbuzz.backend.model.ChatDoc;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ChatRepository extends MongoRepository<ChatDoc, String> {
    List<ChatDoc> findTop50ByMatchIdOrderByAtDesc(String matchId);
}
