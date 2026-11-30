package com.example.zipfit.service;

import com.example.zipfit.dto.notice.UpdateReviewRuleRequest;
import com.example.zipfit.dto.notice.UpdateReviewRuleRequest.ValueState;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.NoticeExtractRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

@Service
@RequiredArgsConstructor
public class NoticeRuleReviewService {

    private final NoticeExtractRepository repository;

    @Transactional
    public long addRule(long noticeId, UpdateReviewRuleRequest request) {
        if (!repository.lockNoticeForReview(noticeId)) {
            throw new BusinessException(ErrorCode.NOTICE_NOT_FOUND);
        }
        return repository.insertReviewRule(noticeId, validateRule(request), request);
    }

    @Transactional
    public void approveNotice(long noticeId) {
        // 조건 수정과 승인이 같은 공고에서 동시에 진행되지 않도록 공고 행을 먼저 잠근다.
        if (!repository.lockNoticeForReview(noticeId)) {
            throw new BusinessException(ErrorCode.NOTICE_NOT_FOUND);
        }
        if (!repository.hasRules(noticeId)) {
            throw new BusinessException(ErrorCode.NOTICE_REVIEW_RULES_REQUIRED);
        }
        repository.verifyReviewedRules(noticeId);
        repository.approveReviewedNotice(noticeId);
    }

    @Transactional
    public void updateRule(long ruleId, UpdateReviewRuleRequest request) {
        if (!repository.lockReviewRule(ruleId)) {
            throw new BusinessException(ErrorCode.REVIEW_RULE_NOT_FOUND);
        }
        repository.updateReviewRule(ruleId, validateRule(request), request);
    }

    private String validateRule(UpdateReviewRuleRequest request) {
        if (request.valueState() == ValueState.VALUE
                && request.valueNum() == null
                && (request.valueText() == null || request.valueText().isBlank())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        if (request.quote() != null && request.quote().getBytes(StandardCharsets.UTF_8).length > 65_535) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        return repository.findRuleFieldCode(request.fieldCode())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_RULE_FIELD_CODE));
    }
}
