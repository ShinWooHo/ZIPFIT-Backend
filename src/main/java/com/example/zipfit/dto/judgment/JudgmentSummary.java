package com.example.zipfit.dto.judgment;

import com.example.zipfit.constant.JudgmentStatus;

// 공고 번호, 제목과 이번 요청에서 계산한 판정 상태를 담는다.
public record JudgmentSummary(long noticeId, String title, JudgmentStatus status) {
}
