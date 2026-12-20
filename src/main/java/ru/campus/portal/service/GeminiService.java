package ru.campus.portal.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Service
public class GeminiService {
    public enum Status { ANSWER, UNAVAILABLE, BLOCKED }
    public enum Reason {
        NONE, DISABLED, MISSING_KEY, INVALID_MODEL, AUTHORIZATION, MODEL_UNAVAILABLE,
        QUOTA, TIMEOUT, NETWORK, EMPTY_RESPONSE, PROVIDER_ERROR, NO_CONSENT,
        PRIVATE_REQUEST, LOCAL_BUDGET
    }
    public record Result(Status status, String text, Reason reason) {
        public Result(Status status, String text) { this(status, text, Reason.NONE); }
    }
    public record Turn(String role, String text) {}
    private final RestClient client;
    private final Reason configuration;
    private final String model;

    @Autowired
    public GeminiService(@Value("${campus.gemini.enabled:false}") boolean enabled,
                         @Value("${campus.gemini.key:}") String key,
                         @Value("${campus.gemini.model:gemini-3.5-flash-lite}") String model) {
        this(client(key), !enabled ? Reason.DISABLED : key.isBlank() ? Reason.MISSING_KEY : Reason.NONE, model);
        org.slf4j.LoggerFactory.getLogger(GeminiService.class)
                .info("Campus AI configuration status={}", configuration);
    }

    GeminiService(RestClient client, boolean enabled, String model) {
        this(client, enabled ? Reason.NONE : Reason.DISABLED, model);
    }

    private GeminiService(RestClient client, Reason configuration, String model) {
        this.client = client;
        this.model = model;
        this.configuration = configuration == Reason.NONE && !model.matches("gemini-[a-z0-9][a-z0-9.-]{0,69}")
                ? Reason.INVALID_MODEL : configuration;
    }

    private static RestClient client(String key) {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder().baseUrl("https://generativelanguage.googleapis.com")
                .requestFactory(factory).defaultHeader("x-goog-api-key", key).build();
    }

    public boolean available() { return configuration == Reason.NONE; }
    public Reason configurationReason() { return configuration; }

    public Result answer(List<Turn> history, String message) {
        if (!available()) return unavailable(configuration);
        var contents = new ArrayList<Map<String,Object>>();
        for (var turn : history) contents.add(content(turn.role(), turn.text()));
        contents.add(content("user", message));
        try {
            var response = client.post().uri("/v1beta/models/{model}:generateContent", model)
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .body(Map.of("contents", contents,
                            "systemInstruction", Map.of("parts", List.of(Map.of("text", """
                                    You are Campus AI, a tutor for general academic topics and programming.
                                    Reply in the interface language: %s. Honor an explicit request for another language. For follow-up questions use
                                    the provided academic conversation. Explain uncertainty. Do not invent portal
                                    records, ask for personal data, or claim to execute actions. Use concise Markdown.
                                    """.formatted(ru.campus.portal.config.PortalMessages.locale().getDisplayLanguage(java.util.Locale.ENGLISH))))),
                            "generationConfig", Map.of("maxOutputTokens", 768, "candidateCount", 1)))
                    .retrieve().body(JsonNode.class);
            return read(response);
        } catch (RestClientResponseException error) {
            int code = error.getStatusCode().value();
            // Inspect only for the provider's machine-readable invalid-key marker. Never log the body.
            if (code == 401 || code == 403 || (code == 400 && error.getResponseBodyAsString().contains("API_KEY_INVALID")))
                return unavailable(Reason.AUTHORIZATION);
            if (code == 404) return unavailable(Reason.MODEL_UNAVAILABLE);
            if (code == 429) return unavailable(Reason.QUOTA);
            if (code == 408 || code == 504) return unavailable(Reason.TIMEOUT);
            return unavailable(Reason.PROVIDER_ERROR);
        } catch (RestClientException error) {
            for (Throwable cause = error; cause != null; cause = cause.getCause()) {
                if (cause instanceof HttpTimeoutException || cause instanceof SocketTimeoutException)
                    return unavailable(Reason.TIMEOUT);
            }
            return unavailable(Reason.NETWORK);
        }
    }

    private static Result unavailable(Reason reason) { return new Result(Status.UNAVAILABLE, null, reason); }

    private static Map<String,Object> content(String role, String text) {
        return Map.of("role", role, "parts", List.of(Map.of("text", text)));
    }

    static Result read(JsonNode response) {
        if (response == null) return unavailable(Reason.EMPTY_RESPONSE);
        if (!response.path("promptFeedback").path("blockReason").asText("").isEmpty())
            return new Result(Status.BLOCKED, null);
        var candidate = response.path("candidates").path(0);
        String reason = candidate.path("finishReason").asText();
        if (!reason.isEmpty() && !List.of("STOP", "MAX_TOKENS").contains(reason))
            return new Result(Status.BLOCKED, null);
        var answer = new StringBuilder();
        for (var part : candidate.path("content").path("parts")) {
            if (part.path("thought").asBoolean() || !part.path("text").isTextual()) continue;
            String text = part.path("text").asText();
            answer.append(text, 0, Math.min(text.length(), 4000 - answer.length()));
            if (answer.length() == 4000) break;
        }
        return answer.toString().isBlank() ? unavailable(Reason.EMPTY_RESPONSE)
                : new Result(Status.ANSWER, answer.toString());
    }
}
