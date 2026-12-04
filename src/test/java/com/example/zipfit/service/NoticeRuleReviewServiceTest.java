package com.example.zipfit.service;

import com.example.zipfit.dto.notice.UpdateReviewRuleRequest;
import com.example.zipfit.dto.notice.ShNoticeDetails;
import com.example.zipfit.dto.notice.UpdateReviewRuleRequest.ValueState;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.NoticeExtractRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class NoticeRuleReviewServiceTest {

    private final NoticeExtractRepository repository = mock(NoticeExtractRepository.class);
    private final JsonMapper jsonMapper = new JsonMapper();
    private final NoticeRuleReviewService service = new NoticeRuleReviewService(repository, jsonMapper);

    @Test
    void SH_승인에서_대표_접수일과_검수된_공급정보를_공개_전에_저장한다() {
        when(repository.lockNoticeForReview(176L)).thenReturn(true);
        when(repository.hasRules(176L)).thenReturn(true);
        when(repository.isShNotice(176L)).thenReturn(true);
        var supply = new ShNoticeDetails.Supply(" 단지 A ", "서울", "36형", 10, "원문", 3);
        var details = new ShNoticeDetails(List.of(
                new ShNoticeDetails.Schedule("2026-12-04T10:00", "2026-12-05", "원문", 2),
                new ShNoticeDetails.Schedule("2026-12-03T09:00", "2026-12-06T18:00", "원문", 2)
        ), List.of(supply, supply));

        service.approveNotice(176L, 7L, details);

        var order = inOrder(repository);
        order.verify(repository).saveReviewedShDetails(176L,
                LocalDateTime.of(2026, 12, 3, 9, 0), LocalDateTime.of(2026, 12, 6, 18, 0),
                "서울특별시",
                List.of(new ShNoticeDetails.Supply("단지 A", "서울", "36형", 10, null, 0)));
        order.verify(repository).approveReviewedNotice(176L);
    }

    @Test
    void 검수_공고에_조건을_추가하고_새_조건_번호를_반환한다() {
        var request = new UpdateReviewRuleRequest(null, null, "MONTHLY_INCOME_MAX", null,
                ValueState.VALUE, new BigDecimal("3200000"), null, null, null, null, null, null);
        when(repository.lockNoticeForReview(176L)).thenReturn(true);
        when(repository.findRuleFieldCode("MONTHLY_INCOME_MAX")).thenReturn(Optional.of("MONTHLY_INCOME_MAX"));
        when(repository.insertReviewRule(176L, "MONTHLY_INCOME_MAX", request)).thenReturn(43L);

        assertThat(service.addRule(176L, request)).isEqualTo(43L);

        var order = inOrder(repository);
        order.verify(repository).lockNoticeForReview(176L);
        order.verify(repository).findRuleFieldCode("MONTHLY_INCOME_MAX");
        order.verify(repository).insertReviewRule(176L, "MONTHLY_INCOME_MAX", request);
        order.verifyNoMoreInteractions();
    }

    @Test
    void 수정은_조건과_변경_전후_검수_이력을_저장한다() {
        var request = new UpdateReviewRuleRequest(null, null, "MONTHLY_INCOME_MAX", null,
                ValueState.VALUE, new BigDecimal("3200000"), null, null, null, null, null, null);
        when(repository.lockReviewRule(42L)).thenReturn(Optional.of(108L));
        when(repository.findRuleFieldCode("MONTHLY_INCOME_MAX")).thenReturn(Optional.of("MONTHLY_INCOME_MAX"));
        when(repository.findReviewRuleValues(42L))
                .thenReturn(Map.of("fieldCode", "MONTHLY_INCOME_MAX", "valueNum", new BigDecimal("3000000.00")))
                .thenReturn(Map.of("fieldCode", "MONTHLY_INCOME_MAX", "valueNum", new BigDecimal("3200000.00")));

        service.updateRule(42L, 7L, request);

        verify(repository).lockReviewRule(42L);
        verify(repository).findRuleFieldCode("MONTHLY_INCOME_MAX");
        var before = ArgumentCaptor.forClass(String.class);
        var after = ArgumentCaptor.forClass(String.class);
        var order = inOrder(repository);
        order.verify(repository).findReviewRuleValues(42L);
        order.verify(repository).updateReviewRule(42L, "MONTHLY_INCOME_MAX", request);
        order.verify(repository).findReviewRuleValues(42L);
        order.verify(repository).insertReviewLog(eq(108L), eq(42L), eq(7L),
                before.capture(), after.capture(), eq("EDIT"));

        var beforeValues = jsonMapper.readTree(before.getValue());
        var afterValues = jsonMapper.readTree(after.getValue());
        assertThat(beforeValues.get("fieldCode").asString()).isEqualTo("MONTHLY_INCOME_MAX");
        assertThat(beforeValues.get("valueNum").decimalValue()).isEqualByComparingTo("3000000");
        assertThat(afterValues.get("fieldCode").asString()).isEqualTo("MONTHLY_INCOME_MAX");
        assertThat(afterValues.get("valueNum").decimalValue()).isEqualByComparingTo("3200000");
        verifyNoMoreInteractions(repository);
    }

    @Test
    void 긴_원문은_검수_이력의_TEXT_열_한도에_맞게_기록한다() {
        String quote = "\t".repeat(40_000);
        var request = new UpdateReviewRuleRequest(null, null, "MONTHLY_INCOME_MAX", null,
                ValueState.VALUE, new BigDecimal("3200000"), null, null, null, null, quote, null);
        when(repository.lockReviewRule(42L)).thenReturn(Optional.of(108L));
        when(repository.findRuleFieldCode("MONTHLY_INCOME_MAX")).thenReturn(Optional.of("MONTHLY_INCOME_MAX"));
        when(repository.findReviewRuleValues(42L)).thenReturn(Map.of("quote", quote));

        service.updateRule(42L, 7L, request);

        var before = ArgumentCaptor.forClass(String.class);
        var after = ArgumentCaptor.forClass(String.class);
        verify(repository).insertReviewLog(eq(108L), eq(42L), eq(7L),
                before.capture(), after.capture(), eq("EDIT"));
        for (String value : new String[]{before.getValue(), after.getValue()}) {
            assertThat(value.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(65_535);
            assertThat(jsonMapper.readTree(value).get("quoteTruncated").asBoolean()).isTrue();
        }
    }

    @Test
    void 조건이_없는_검수_공고는_승인할_수_없다() {
        when(repository.lockNoticeForReview(108L)).thenReturn(true);

        assertThatThrownBy(() -> service.approveNotice(108L, 7L))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTICE_REVIEW_RULES_REQUIRED));

        verify(repository).lockNoticeForReview(108L);
        verify(repository).hasRules(108L);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void 검수_대상이_아닌_공고는_승인할_수_없다() {
        assertThatThrownBy(() -> service.approveNotice(108L, 7L))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTICE_NOT_FOUND));

        verify(repository).lockNoticeForReview(108L);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void 승인할_때_검수_조건과_공고_상태를_저장하고_이력을_남긴다() {
        when(repository.lockNoticeForReview(108L)).thenReturn(true);
        when(repository.hasRules(108L)).thenReturn(true);

        service.approveNotice(108L, 7L);

        var order = inOrder(repository);
        order.verify(repository).lockNoticeForReview(108L);
        order.verify(repository).hasRules(108L);
        order.verify(repository).verifyReviewedRules(108L);
        order.verify(repository).approveReviewedNotice(108L);
        order.verify(repository).insertReviewLog(108L, null, 7L, "REVIEW_REQUIRED", "APPROVED", "APPROVE");
        order.verifyNoMoreInteractions();
    }
}
