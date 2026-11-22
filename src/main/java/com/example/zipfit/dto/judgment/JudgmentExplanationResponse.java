package com.example.zipfit.dto.judgment;

import com.example.zipfit.constant.JudgmentStatus;
import com.example.zipfit.dto.judgment.FinalJudgmentResponse.ReviewReason;

public record JudgmentExplanationResponse(
        long noticeId, JudgmentStatus status, ReviewReason reviewReason, String explanation
) {}
