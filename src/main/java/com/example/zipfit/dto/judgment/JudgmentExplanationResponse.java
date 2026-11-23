package com.example.zipfit.dto.judgment;

import com.example.zipfit.constant.JudgmentStatus;
import com.example.zipfit.dto.judgment.FinalJudgmentResponse.ReviewReason;

// status와 reviewReason은 ZIPFIT 규칙 엔진에서 가져오고, explanation은 Claude가 작성한다.
// 판정 상태가 확정되면 reviewReason은 null이다.
public record JudgmentExplanationResponse(
        long noticeId, JudgmentStatus status, ReviewReason reviewReason, String explanation
) {}
