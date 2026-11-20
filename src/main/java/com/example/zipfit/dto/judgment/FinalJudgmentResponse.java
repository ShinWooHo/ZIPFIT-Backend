package com.example.zipfit.dto.judgment;

import com.example.zipfit.constant.JudgmentStatus;

// 16번이 판정한 공고와 결과를 반환하고, 미확정이면 화면에서 안내할 사유를 함께 보낸다.
public record FinalJudgmentResponse(long noticeId, JudgmentStatus status, ReviewReason reviewReason) {
    public enum ReviewReason {
        // 공고 전체의 추출 상태가 APPROVED가 아니다.
        NOTICE_NOT_APPROVED,
        // 추가 답변만 채우면 충족할 수 있는 자격 경로가 있다.
        ADDITIONAL_ANSWERS_REQUIRED,
        // 기본정보나 규칙 상태를 더 확인해야 자격을 확정할 수 있다.
        PROFILE_OR_RULES_UNAVAILABLE
    }
}
