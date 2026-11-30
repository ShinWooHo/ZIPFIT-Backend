package com.example.zipfit.service;

import com.example.zipfit.constant.NoticeExtractStatus;
import com.example.zipfit.dto.notice.UpdateReviewRuleRequest;
import com.example.zipfit.dto.notice.UpdateReviewRuleRequest.ValueState;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.NoticeExtractRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class NoticeRuleReviewService {

    private static final int TEXT_MAX_BYTES = 65_535;
    private static final int QUOTE_PREVIEW_LENGTH = 4096;

    private final NoticeExtractRepository repository;
    private final JsonMapper jsonMapper;

    @Transactional
    public long addRule(long noticeId, UpdateReviewRuleRequest request) {
        if (!repository.lockNoticeForReview(noticeId)) {
            throw new BusinessException(ErrorCode.NOTICE_NOT_FOUND);
        }
        return repository.insertReviewRule(noticeId, validateRule(request), request);
    }

    @Transactional
    public void approveNotice(long noticeId, long adminId) {
        // 조건 수정과 승인이 같은 공고에서 동시에 진행되지 않도록 공고 행을 먼저 잠근다.
        if (!repository.lockNoticeForReview(noticeId)) {
            throw new BusinessException(ErrorCode.NOTICE_NOT_FOUND);
        }
        if (!repository.hasRules(noticeId)) {
            throw new BusinessException(ErrorCode.NOTICE_REVIEW_RULES_REQUIRED);
        }
        repository.verifyReviewedRules(noticeId);
        repository.approveReviewedNotice(noticeId);
        repository.insertReviewLog(noticeId, null, adminId, NoticeExtractStatus.REVIEW_REQUIRED.name(),
                NoticeExtractStatus.APPROVED.name(), "APPROVE");
    }

    @Transactional
    public void updateRule(long ruleId, long adminId, UpdateReviewRuleRequest request) {
        long noticeId = repository.lockReviewRule(ruleId)
                .orElseThrow(() -> new BusinessException(ErrorCode.REVIEW_RULE_NOT_FOUND));
        String fieldCode = validateRule(request);
        String before = snapshotJson(repository.findReviewRuleValues(ruleId));
        repository.updateReviewRule(ruleId, fieldCode, request);
        String after = snapshotJson(repository.findReviewRuleValues(ruleId));
        repository.insertReviewLog(noticeId, ruleId, adminId, before, after, "EDIT");
    }

    private String snapshotJson(Map<String, Object> values) {
        String json = jsonMapper.writeValueAsString(values);
        if (json.getBytes(StandardCharsets.UTF_8).length <= TEXT_MAX_BYTES) {
            return json;
        }

        // 원문 인용구를 JSON으로 이스케이프할 때 로그의 TEXT 한도를 넘을 수 있다.
        String quote = (String) values.get("quote");
        int end = quote.offsetByCodePoints(0, Math.min(quote.codePointCount(0, quote.length()), QUOTE_PREVIEW_LENGTH));
        var preview = new LinkedHashMap<>(values);
        preview.put("quote", quote.substring(0, end));
        preview.put("quoteTruncated", true);
        return jsonMapper.writeValueAsString(preview);
    }

    private String validateRule(UpdateReviewRuleRequest request) {
        if (request.valueState() == ValueState.VALUE
                && request.valueNum() == null
                && (request.valueText() == null || request.valueText().isBlank())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        if (request.quote() != null && request.quote().getBytes(StandardCharsets.UTF_8).length > TEXT_MAX_BYTES) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        return repository.findRuleFieldCode(request.fieldCode())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_RULE_FIELD_CODE));
    }
}
