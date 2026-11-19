package com.example.zipfit.dto.judgment;

import tools.jackson.databind.JsonNode;

import java.util.Map;

// answers의 키는 13번 질문의 inputCode이고 값은 질문 형식에 맞는 JSON 값이다.
public record FinalJudgmentRequest(Map<String, JsonNode> answers) {
}
