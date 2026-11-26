package com.example.zipfit.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;

import com.example.zipfit.repository.NoticeExtractRepository;
import com.example.zipfit.client.NoticeExtractClient;
import com.example.zipfit.constant.NoticeExtractStatus;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class NoticeExtractService { // 공고문 pdf에서 자격 조건 추출
    private final NoticePdfTextExtractor textExtractor; // 글자 수 확인용
    private final NoticeExtractClient client; // 클로드 호출
    private final JsonMapper jsonMapper; // json 글자 자바객체로 변환
    private final NoticeExtractRepository repository; // 추출 기록·규칙 저장

    // 추출 결과 및 토큰 사용량
    public record ExtractResult(NoticeExtraction extraction, List<NoticePdfTextExtractor.PageText> pages,
                                int inputTokens, int outputTokens){}

    // pdf 1건을 한 모델로 추출, 글자를 못 읽는 pdf면 null
    public ExtractResult extractOnce(String model, Path pdf) throws IOException{
        List<NoticePdfTextExtractor.PageText> pages = textExtractor.extract(pdf);
        if(textExtractor.isUnreadable(pages)) {
            return null; // 이미지pdf는 보내지 않고 확인 필요로 넘김
        }

        NoticeExtractClient.ExtractAnswer answer = client.send(
                model, pdf, NoticeExtractPrompt.PROMPT, NoticeExtractSchema.schema()
        );

        NoticeExtraction extraction = jsonMapper.readValue(answer.text(), NoticeExtraction.class);

        return new ExtractResult(extraction, pages, answer.inputTokens(), answer.outputTokens());
    }

    // "가. 수급자, 나. 국가유공자"처럼 붙어 온 계층을 하나씩 나눔, 공통 조건이면 null 하나
    static List<String> splitSegments(String segment) {
        if (segment == null || segment.isBlank()) {
            return Collections.singletonList(null);
        }
        return Arrays.stream(segment.split(","))
                .map(String::strip)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    // 금액 단위면 원으로 바꾸고, %·세·년 같은 단위는 숫자 그대로
    static BigDecimal toValueNum(BigDecimal number, String unit) {
        if (number == null) return null;
        if (unit != null && unit.strip().endsWith("원")) {
            return NoticeAmountConverter.toWon(number, unit);
        }
        return number;
    }

    // "2026-03-15" 글자를 날짜로 바꿈, 없거나 형식이 틀리면 null
    static LocalDateTime toNoticeDate(String noticeDate) {
        if (noticeDate == null || noticeDate.isBlank()) return null;
        try {
            return LocalDate.parse(noticeDate.strip()).atStartOfDay();
        } catch (DateTimeParseException e) {
            return null; // 모델이 "2026.03.15"처럼 다른 형식으로 줄 수 있음
        }
    }

    // 공백·줄바꿈을 전부 지움, pdf는 단어 사이 공백이 깨져서
    static String compact(String text) {
        return text == null ? "" : text.replaceAll("\\s+", "");
    }

    // 근거 문구가 원문에 그대로 있는지
    static boolean isQuoted(String quote, String compactSource) {
        String q = compact(quote);
        return !q.isEmpty() && compactSource.contains(q);
    }

    // 추출 결과를 실행 기록과 규칙 줄로 저장하고, 검증 통과 여부를 돌려줌
    @Transactional
    public boolean save(long noticeId, String model, String stage, ExtractResult result) {
        repository.deleteRules(noticeId); // 같은 공고를 다시 돌려도 규칙이 쌓이지 않게

        String source = compact(result.pages().stream()
                .map(NoticePdfTextExtractor.PageText::text)
                .reduce("", String::concat)); // 원문 전체를 공백 없이 한 덩어리로

        List<NoticeExtraction.Rule> rules = result.extraction().rules();
        boolean passed = !rules.isEmpty()
                && rules.stream().allMatch(rule -> isQuoted(rule.quote(), source)); // 규칙이 1개 이상이고 모든 근거 문구가 원문에 있으면 통과

        long runId = repository.insertRun(noticeId, model, stage, passed ? "PASS" : "FAIL",
                result.inputTokens(), result.outputTokens());
        for (NoticeExtraction.Rule rule : rules) {
            BigDecimal valueNum = toValueNum(rule.number(), rule.unit());
            for (String segment : splitSegments(rule.segment())) {
                repository.insertRule(noticeId, runId, rule, segment, valueNum, isQuoted(rule.quote(), source)); // 계층마다 한 줄
            }
        }

        NoticeExtractStatus status = passed ? NoticeExtractStatus.APPROVED : NoticeExtractStatus.REVIEW_REQUIRED;
        repository.updateNotice(noticeId,
                toNoticeDate(result.extraction().noticeDate()),
                status.name()); // 통과면 판정에 사용, 아니면 관리자 확인

        return passed;
    }
}