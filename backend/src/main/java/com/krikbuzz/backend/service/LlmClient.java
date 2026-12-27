package com.krikbuzz.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** OpenAI-compatible chat call for Gemini, Groq or OpenRouter. Never throws. */
@Service
public class LlmClient {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final ObjectMapper mapper;
    private final String key;
    private final String url;
    private final String model;

    public LlmClient(ObjectMapper mapper, @Value("${llm.provider}") String provider,
                     @Value("${llm.api-key}") String key, @Value("${llm.model}") String model) {
        this.mapper = mapper;
        this.key = key;
        this.url = switch (provider) {
            case "groq" -> "https://api.groq.com/openai/v1/chat/completions";
            case "openrouter" -> "https://openrouter.ai/api/v1/chat/completions";
            default -> "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions";
        };
        this.model = !model.isBlank() ? model
            : provider.equals("groq") || provider.equals("openrouter") ? "openai/gpt-oss-20b" : "gemini-3.1-flash-lite";
        LoggerFactory.getLogger(getClass()).info("LLM enabled={} provider={} model={}", !key.isBlank(), provider, this.model);
    }

    public boolean enabled() { return !key.isBlank(); }

    public Optional<String> complete(String system, String user) {
        if (!enabled()) return Optional.empty();
        try {
            var body = new LinkedHashMap<String, Object>();
            body.put("model", model);
            body.put("max_tokens", 400);
            if (model.contains("gpt-oss")) body.put("reasoning_effort", "low");
            body.put("messages", List.of(
                Map.of("role", "system", "content", system), Map.of("role", "user", "content", user)));
            var request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(8))
                .header("Authorization", "Bearer " + key)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                .build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                LoggerFactory.getLogger(getClass()).warn("LLM returned HTTP {}", response.statusCode());
                return Optional.empty();
            }
            String text = mapper.readTree(response.body()).at("/choices/0/message/content").asText("").trim();
            LoggerFactory.getLogger(getClass()).info("LLM reply: {}", text);
            return text.isEmpty() ? Optional.empty() : Optional.of(text);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (Exception e) {
            LoggerFactory.getLogger(getClass()).warn("LLM call failed: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
