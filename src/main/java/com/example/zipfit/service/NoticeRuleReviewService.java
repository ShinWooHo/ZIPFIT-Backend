package com.example.zipfit.service;

import com.example.zipfit.constant.NoticeExtractStatus;
import com.example.zipfit.constant.RegionCatalog;
import com.example.zipfit.dto.notice.UpdateReviewRuleRequest;
import com.example.zipfit.dto.notice.ShNoticeDetails;
import com.example.zipfit.dto.notice.UpdateReviewRuleRequest.ValueState;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.NoticeExtractRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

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
        approveNotice(noticeId, adminId, null);
    }

    @Transactional
    public void approveNotice(long noticeId, long adminId, ShNoticeDetails reviewedDetails) {
        // 조건 수정과 승인이 같은 공고에서 동시에 진행되지 않도록 공고 행을 먼저 잠근다.
        if (!repository.lockNoticeForReview(noticeId)) {
            throw new BusinessException(ErrorCode.NOTICE_NOT_FOUND);
        }
        if (!repository.hasRules(noticeId)) {
            throw new BusinessException(ErrorCode.NOTICE_REVIEW_RULES_REQUIRED);
        }
        // 검수 화면에서 수정한 내용을 우선 사용한다. 본문 없이 승인하면 SH 추출 초안을 반영한다.
        if (reviewedDetails == null && repository.isShNotice(noticeId)) {
            reviewedDetails = repository.findShDetailsDraft(noticeId)
                    .map(draft -> jsonMapper.readValue(draft, ShNoticeDetails.class))
                    .orElse(null);
        }
        if (reviewedDetails != null) {
            saveShDetails(noticeId, reviewedDetails);
        }
        repository.verifyReviewedRules(noticeId);
        repository.approveReviewedNotice(noticeId);
        repository.insertReviewLog(noticeId, null, adminId, NoticeExtractStatus.REVIEW_REQUIRED.name(),
                NoticeExtractStatus.APPROVED.name(), "APPROVE");
    }

    private void saveShDetails(long noticeId, ShNoticeDetails details) {
        if (!repository.isShNotice(noticeId) || details.schedules() == null || details.supplies() == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        LocalDateTime first = null;
        LocalDateTime last = null;
        for (var schedule : details.schedules()) {
            if (schedule == null) throw new BusinessException(ErrorCode.INVALID_INPUT);
            LocalDateTime start = parseDate(schedule.start(), false);
            LocalDateTime end = parseDate(schedule.end(), true);
            if (start != null && end != null && start.isAfter(end)) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }
            if (start != null && (first == null || start.isBefore(first))) first = start;
            if (end != null && (last == null || end.isAfter(last))) last = end;
        }
        if (first != null && last != null && first.isAfter(last)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        List<ShNoticeDetails.Supply> supplies = details.supplies().stream().map(supply -> {
            if (supply == null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }
            // AI 추출은 호수를 모르면 -1을 넣음 (추출 형식이 숫자만 받음) → '모름'(null)으로 저장
            Integer count = Integer.valueOf(-1).equals(supply.supplyCount()) ? null : supply.supplyCount();
            if (count != null && count < 0) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }
            var row = new ShNoticeDetails.Supply(clean(supply.complexName(), 100), clean(supply.location(), 200),
                    clean(supply.houseType(), 200), count, null, 0);
            if (row.complexName() == null && row.location() == null && row.houseType() == null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }
            return row;
        }).distinct().toList();
        String region = supplies.stream()
                .map(ShNoticeDetails.Supply::location)
                .filter(Objects::nonNull)
                .map(location -> location.split("\\s+", 2)[0])
                .map(RegionCatalog::officialName)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.joining(", "));
        repository.saveReviewedShDetails(noticeId, first, last, region, supplies);
    }

    private static LocalDateTime parseDate(String value, boolean end) {
        if (value == null || value.isBlank()) return null;
        try {
            String date = value.strip();
            if (date.length() == 10) {
                return LocalDate.parse(date).atTime(end ? 23 : 0, end ? 59 : 0, end ? 59 : 0);
            }
            return LocalDateTime.parse(date);
        } catch (DateTimeParseException e) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
    }

    private static String clean(String value, int limit) {
        if (value == null || value.isBlank()) return null;
        String cleaned = value.strip();
        if (cleaned.length() > limit) throw new BusinessException(ErrorCode.INVALID_INPUT);
        return cleaned;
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
