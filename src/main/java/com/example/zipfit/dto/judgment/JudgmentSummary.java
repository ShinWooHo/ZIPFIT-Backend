package com.example.zipfit.dto.judgment;

import com.example.zipfit.constant.JudgmentStatus;

// 공고 번호, 제목, 판정 상태와 저장된 최종 결과 사용 여부를 목록 한 항목으로 반환한다.
public record JudgmentSummary(long noticeId, String title, JudgmentStatus status, boolean finalResult) {
}
