package com.krikbuzz.backend.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "chat")
public record ChatDoc(@Id String id, String matchId, String userId, String name, String text, long at) {}
