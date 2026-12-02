package com.example.zipfit.dto.notice;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record UpdateReviewRuleRequest(
        @Size(max = 50) String segment,
        @Positive @Max(127) Integer rankNo,
        @NotBlank @Size(max = 40) String fieldCode,
        @Positive @Max(127) Integer householdSize,
        @NotNull ValueState valueState,
        @PositiveOrZero @Digits(integer = 13, fraction = 2) BigDecimal valueNum,
        @Size(max = 200) String valueText,
        @Size(max = 50) String incomeBasis,
        @Size(max = 20) String addonKind,
        @PositiveOrZero @Max(127) Integer childTier,
        String quote,
        @Positive @Max(32767) Integer quotePage
) {
    public enum ValueState {
        VALUE, NONE, NOT_STATED, NEEDS_REVIEW
    }
}
