package com.ticketdrop.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Resilient LLM Gateway wrapped in a Resilience4j Circuit Breaker.
 * Automatically degrades to grounded deterministic intelligence if the API key is not set,
 * quota is exceeded, or upstream latency spikes — ensuring zero user-facing errors.
 */
@Service
public class GeminiLlmClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiLlmClient.class);

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String model;
    private final CircuitBreaker circuitBreaker;

    public GeminiLlmClient(
            ObjectMapper objectMapper,
            @Value("${app.gemini.api-key:}") String apiKey,
            @Value("${app.gemini.model:gemini-4-hydrogen}") String model
    ) {
        this.objectMapper = objectMapper;
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.model = model;

        CircuitBreakerConfig cbConfig = CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(10)
                .minimumNumberOfCalls(3)
                .failureRateThreshold(50.0f)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .permittedNumberOfCallsInHalfOpenState(2)
                .build();
        this.circuitBreaker = CircuitBreakerRegistry.of(cbConfig).circuitBreaker("geminiLlm");

        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(Duration.ofSeconds(4));
        rf.setReadTimeout(Duration.ofSeconds(12));
        this.restClient = RestClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com")
                .requestFactory(rf)
                .build();
    }

    public boolean isConfigured() {
        return !apiKey.isBlank() && !apiKey.startsWith("your-") && !apiKey.contains("change-me");
    }

    public String getCircuitState() {
        return circuitBreaker.getState().name();
    }

    public Optional<String> generateText(String systemInstruction, String userPrompt) {
        if (!isConfigured()) {
            return Optional.empty();
        }

        try {
            return circuitBreaker.executeSupplier(() -> callGeminiApi(systemInstruction, userPrompt));
        } catch (Throwable ex) {
            log.warn("Resilience4j CircuitBreaker fallback triggered (state={}): {}",
                    circuitBreaker.getState(), ex.getMessage());
            return Optional.empty();
        }
    }

    private Optional<String> callGeminiApi(String systemInstruction, String userPrompt) {
        Map<String, Object> body = Map.of(
                "system_instruction", Map.of(
                        "parts", List.of(Map.of("text", systemInstruction))
                ),
                "contents", List.of(Map.of(
                        "role", "user",
                        "parts", List.of(Map.of("text", userPrompt))
                )),
                "generationConfig", Map.of(
                        "temperature", 0.35,
                        "maxOutputTokens", 450
                )
        );

        String rawBody = restClient.post()
                .uri(uriBuilder -> uriBuilder
                        .path("/v1beta/models/{model}:generateContent")
                        .queryParam("key", apiKey)
                        .build(model))
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);

        if (rawBody == null || rawBody.isBlank()) {
            return Optional.empty();
        }
        JsonNode response;
        try {
            response = objectMapper.readTree(rawBody);
        } catch (Exception ex) {
            throw new IllegalStateException("Invalid JSON from Gemini API", ex);
        }

        if (response != null
                && response.has("candidates")
                && response.get("candidates").isArray()
                && !response.get("candidates").isEmpty()) {
            JsonNode textNode = response.get("candidates").get(0)
                    .path("content").path("parts").path(0).path("text");
            if (!textNode.isMissingNode() && !textNode.asText().isBlank()) {
                return Optional.of(textNode.asText().trim());
            }
        }
        return Optional.empty();
    }
}
