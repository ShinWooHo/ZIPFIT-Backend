package com.example.zipfit.dto.chatbot;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

import java.util.Map;

public record ChatbotRequest(
        @NotBlank @Size(max = 2000) String message,
        // 공고 번호와 대화 번호가 모두 없으면 새 입력 도움 대화를 시작한다.
        @Positive Long noticeId,
        // 후속 질문은 이전 응답의 sessionId를 보내 같은 대화를 이어 간다.
        @Positive Long sessionId,
        // 공고별 추가 답변은 이번 요청의 판정 근거 계산에 사용한다.
        Map<String, JsonNode> answers,
        // 처음 동의할 때 true를 보낸다. 이미 동의한 회원은 생략할 수 있다.
        Boolean consent
) {
}
