package com.example.zipfit.dto.judgment;

import com.example.zipfit.constant.JudgmentStatus;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

// 16번이 판정한 공고와 결과를 반환하고, 미확정이면 화면에서 안내할 사유를 함께 보낸다.
public record FinalJudgmentResponse(long noticeId, JudgmentStatus status, ReviewReason reviewReason,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<Condition> conditions) {
    // 17·18번 내부 판정 근거는 자체 조건 목록을 사용한다.
    public FinalJudgmentResponse(long noticeId, JudgmentStatus status, ReviewReason reviewReason) {
        this(noticeId, status, reviewReason, null);
    }

    // 최종 판정 화면에 한 줄씩 표시할 조건 기준, 평가 결과와 공고문 출처다.
    public record Condition(String label, String criterion, JudgmentStatus status, String quote, Integer quotePage) {}

    public enum ReviewReason {
        // 공고 전체의 추출 상태가 APPROVED가 아니다.
        NOTICE_NOT_APPROVED,
        // 추가 답변만 채우면 충족할 수 있는 자격 경로가 있다.
        ADDITIONAL_ANSWERS_REQUIRED,
        // 기본정보나 규칙 상태를 더 확인해야 자격을 확정할 수 있다.
        PROFILE_OR_RULES_UNAVAILABLE
    }
}
