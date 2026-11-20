package com.example.zipfit.constant;

// 15번 응답과 최종 판정 저장에 사용하는 공통 상태 코드다.
public enum JudgmentStatus {
    // 신청 가능 상태다.
    ELIGIBLE,
    // 추가 정보나 기준 확인이 필요하다.
    NEEDS_REVIEW,
    // 필수 신청 조건을 충족하지 못했다.
    INELIGIBLE
}
