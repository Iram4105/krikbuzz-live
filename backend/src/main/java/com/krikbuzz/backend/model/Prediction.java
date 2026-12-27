package com.krikbuzz.backend.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "predictions")
public record Prediction(@Id String id, String matchId, int innings, int overNum, String userId,
                         String userName, String bucket, boolean scored, int points, Integer actualRuns) {}
