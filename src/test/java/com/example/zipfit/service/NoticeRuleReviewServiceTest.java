package com.example.zipfit.service;

import com.example.zipfit.dto.notice.UpdateReviewRuleRequest;
import com.example.zipfit.dto.notice.UpdateReviewRuleRequest.ValueState;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.NoticeExtractRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class NoticeRuleReviewServiceTest {

    private final NoticeExtractRepository repository = mock(NoticeExtractRepository.class);
    private final NoticeRuleReviewService service = new NoticeRuleReviewService(repository);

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
    void 수정은_조건을_저장하고_승인하지_않는다() {
        var request = new UpdateReviewRuleRequest(null, null, "MONTHLY_INCOME_MAX", null,
                ValueState.VALUE, new BigDecimal("3200000"), null, null, null, null, null, null);
        when(repository.lockReviewRule(42L)).thenReturn(true);
        when(repository.findRuleFieldCode("MONTHLY_INCOME_MAX")).thenReturn(Optional.of("MONTHLY_INCOME_MAX"));

        service.updateRule(42L, request);

        verify(repository).lockReviewRule(42L);
        verify(repository).findRuleFieldCode("MONTHLY_INCOME_MAX");
        verify(repository).updateReviewRule(42L, "MONTHLY_INCOME_MAX", request);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void 조건이_없는_검수_공고는_승인할_수_없다() {
        when(repository.lockNoticeForReview(108L)).thenReturn(true);

        assertThatThrownBy(() -> service.approveNotice(108L))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTICE_REVIEW_RULES_REQUIRED));

        verify(repository).lockNoticeForReview(108L);
        verify(repository).hasRules(108L);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void 검수_대상이_아닌_공고는_승인할_수_없다() {
        assertThatThrownBy(() -> service.approveNotice(108L))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTICE_NOT_FOUND));

        verify(repository).lockNoticeForReview(108L);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void 승인할_때_검수_조건을_검증_처리한_뒤_공고를_승인한다() {
        when(repository.lockNoticeForReview(108L)).thenReturn(true);
        when(repository.hasRules(108L)).thenReturn(true);

        service.approveNotice(108L);

        var order = inOrder(repository);
        order.verify(repository).lockNoticeForReview(108L);
        order.verify(repository).hasRules(108L);
        order.verify(repository).verifyReviewedRules(108L);
        order.verify(repository).approveReviewedNotice(108L);
        order.verifyNoMoreInteractions();
    }
}
