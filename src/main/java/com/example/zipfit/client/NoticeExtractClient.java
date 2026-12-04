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

    // API 키가 설정되어 있는지 (없으면 부르기 전에 건너뛰려고)
    public boolean hasApiKey() {
        return !apiKey.isBlank();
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

        return post(model, pdf, prompt, schema);
    }

    // pdf 여러 개와 질문을 한 번에 보내고 json글자 받기 (단지별로 공고문이 따로 붙은 공고)
    public ExtractAnswer send(String model, List<Path> paths, String prompt, Map<String, Object> schema)
            throws IOException {
        if (apiKey.isBlank()) {
            throw new IllegalStateException("ANTHROPIC_API_KEY 없음");
        }
        List<Map<String, Object>> pdfs = new java.util.ArrayList<>();
        for (Path path : paths) {
            pdfs.add(Map.of(
                    "type", "document",
                    "source", Map.of("type", "base64",
                            "media_type", "application/pdf",
                            "data", encodePdf(path))));
        }
        return post(model, pdfs, prompt, schema);
    }

    // pdf가 아닌 파일(hwpx, xlsx)에서 꺼낸 글자와 질문을 보내고 json글자 받기
    public ExtractAnswer sendText(String model, String documentText, String prompt, Map<String, Object> schema) {
        if (apiKey.isBlank()) {
            throw new IllegalStateException("ANTHROPIC_API_KEY 없음");
        }
        return post(model, Map.of("type", "text", "text", "[파일 내용]\n" + documentText), prompt, schema);
    }

    // 자료(pdf 또는 글자) 한 덩이와 질문을 보냄
    private ExtractAnswer post(String model, Map<String, Object> material, String prompt, Map<String, Object> schema) {
        return post(model, List.of(material), prompt, schema);
    }

    // 자료 여러 덩이를 차례로 놓고 맨 뒤에 질문을 붙여 보냄
    private ExtractAnswer post(String model, List<Map<String, Object>> materials, String prompt, Map<String, Object> schema) {
        List<Map<String, Object>> content = new java.util.ArrayList<>(materials);
        content.add(Map.of("type", "text", "text", prompt));

        Map<String, Object> body = Map.of("model", model,
                "max_tokens", 40000,
                "messages", List.of(Map.of("role", "user", "content", content)),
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