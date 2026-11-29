package com.example.zipfit.dto.notice;

import com.example.zipfit.constant.NoticeExtractStatus;

import java.util.List;

/**
 * 공고 자격 조건 조회(GET /notices/{noticeId}/rules) 응답.
 * 조건이 0줄일 때 "아직 추출 전"인지 "추출했는데 없음"인지 구분하도록 추출 상태를 같이 내려준다
 */
public record NoticeRulesResponseDto(
        Long noticeId,                       // 공고 번호
        NoticeExtractStatus extractStatus,   // PENDING(추출 전), APPROVED(검증 통과), REVIEW_REQUIRED(관리자 확인 필요)
        List<NoticeRuleResponseDto> rules    // 조건 목록. 추출한 순서(공통 조건 → 계층별)
) {
}
