package com.example.zipfit.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class NoticeExtractClient { // 공고문 pdf를 클로드한테 보냄
    public static final String FIRST_MODEL = "claude-haiku-5-5"; // 첫 시도
    public static final String RETRY_MODEL = "claude-sonnet-5-5"; // haiku가 실패 시 sonnet으로 재시도

    private final RestClient client;
    private final String apiKey;

    public NoticeExtractClient(@Value("${ANTHROPIC_API_KEY:}") String apikey) {
        this.apiKey = apikey;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();

        factory.setConnectTimeout(Duration.ofSeconds(5)); // 연결 대기 5초

        factory.setReadTimeout(Duration.ofMinutes(10)); // 응답 대기 10분

        client = RestClient.builder().baseUrl("https://api.anthropic.com")
                .requestFactory(factory).build();
    }

    //pdf파일을 json에 담을 수 있는 글자로 변환
    private String encodePdf(Path path) throws IOException {
        return
                Base64.getEncoder().encodeToString(Files.readAllBytes(path));
    }

    public record ExtractAnswer(String text, int inputTokens, int outputTokens) {
    }

    // pdf와 질문을 보내고 json글자 받기
    public ExtractAnswer send(String model, Path path, String prompt, Map<String, Object> schema)
            throws IOException {
        if (apiKey.isBlank()) {
            throw new IllegalStateException("ANTHROPIC_API_KEY 없음");
        }
        Map<String, Object> pdf = Map.of(
                "type", "document",
                "source", Map.of("type", "base64",
                                    "media_type", "application/pdf",
                                    "data", encodePdf(path)
                )
        );

        Map<String, Object> question = Map.of("type", "text", "text", prompt);

        Map<String, Object> body = Map.of("model", model,
                "max_tokens", 40000,
                "messages", List.of(Map.of("role", "user", "content", List.of(pdf, question))),
                "output_config", Map.of("format", Map.of("type", "json_schema", "schema", schema)
                )
        );

        JsonNode response = client.post().uri("/v1/messages")
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);

        return readAnswer(response);
    }

    // 정상 종료한 답에서 글자만 꺼냄
    private ExtractAnswer readAnswer(JsonNode response) {
        if(response == null || !"end_turn".equals(response.path("stop_reason").asString())){
            throw new IllegalStateException("Claude의 답이 정상 종료되지 않음: "
                    + (response == null ? "응답 없음" : response.path("stop_reason").asString()));
        }
        StringBuilder text = new StringBuilder();
        for(JsonNode block : response.path("content")) {
            if("text".equals(block.path("type").asString())){
                text.append(block.path("text").asString());
            }
        }

        JsonNode usage = response.path("usage");
        return new ExtractAnswer(text.toString(),
                usage.path("input_tokens").asInt(),
                usage.path("output_tokens").asInt());
    }
}