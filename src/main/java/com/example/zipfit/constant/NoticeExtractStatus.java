package com.example.zipfit.constant;

// 공고에서 추출한 자격 조건의 처리 상태다. 사용자 신청 자격은 JudgmentStatus로 나타낸다.
public enum NoticeExtractStatus {
    // 공고가 등록됐으며 자격 조건이 아직 확정되지 않았다.
    PENDING,

    // 검증 또는 관리자 승인이 끝나 자격 조건을 판정에 사용할 수 있다.
    APPROVED,

    // 재추출 후에도 검증을 통과하지 못해 관리자가 확인해야 한다.
    REVIEW_REQUIRED
}
