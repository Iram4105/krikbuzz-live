package com.krikbuzz.backend.config;

import com.krikbuzz.backend.model.BallDoc;
import com.krikbuzz.backend.model.ChatDoc;
import com.krikbuzz.backend.model.Prediction;
import com.krikbuzz.backend.model.User;
import jakarta.annotation.PostConstruct;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.stereotype.Component;

@Component
public class MongoIndexes {
    private final MongoTemplate mongo;

    public MongoIndexes(MongoTemplate mongo) { this.mongo = mongo; }

    @PostConstruct
    void create() {
        mongo.indexOps(User.class).ensureIndex(new Index().on("email", Direction.ASC).unique());
        mongo.indexOps(BallDoc.class).ensureIndex(new Index()
            .on("matchId", Direction.ASC).on("seq", Direction.ASC).unique().named("match_seq_idx"));
        mongo.indexOps(BallDoc.class).ensureIndex(new Index().on("expireAt", Direction.ASC).expire(0));
        mongo.indexOps(Prediction.class).ensureIndex(new Index()
            .on("matchId", Direction.ASC).on("innings", Direction.ASC)
            .on("overNum", Direction.ASC).on("userId", Direction.ASC).unique());
        mongo.indexOps(ChatDoc.class).ensureIndex(new Index()
            .on("matchId", Direction.ASC).on("at", Direction.DESC));
    }
}
