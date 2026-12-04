package com.example.zipfit.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import com.example.zipfit.client.NoticeExtractClient;

import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/**
 * 신청현황 파일(pdf, hwpx, xlsx) 하나에서 단지·주택형별 모집 인원과 신청자 수를 뽑는다.
 * 본부마다 표 모양이 달라 Claude에 읽히고, 답의 숫자와 단지명이 파일 글자에 실제로 있는지 코드로 다시 확인한다.
 * 스캔한 pdf는 대조할 글자가 없어서 두 모델이 따로 읽은 숫자가 같을 때만 쓴다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApplyStatusExtractService {
    private static final int MIN_TEXT_LENGTH = 30; // 이보다 글자가 적으면 그림으로 된 pdf로 본다
    private static final int MAX_TEXT_LENGTH = 200_000; // 이보다 긴 글자는 신청현황 표가 아니라고 보고 보내지 않는다

    private final NoticePdfTextExtractor textExtractor;
    private final NoticeExtractClient client;
    private final JsonMapper jsonMapper;

    // result: OK(extraction에 답), REVIEW(두 모델 모두 검사 실패·읽을 수 없는 pdf), ERROR(호출 실패. 저장하지 않고 다음에 다시)
    public record Outcome(String result, ApplyStatusExtraction extraction, String model,
                          int inputTokens, int outputTokens) {
    }

    // file: 받아 둔 첨부 파일, fileName: LH가 붙인 원래 이름(형식을 가리는 데만 씀), postTitle: 글 제목
    public Outcome extract(Path file, String fileName, String postTitle) {
        if (!client.hasApiKey()) {
            return new Outcome("ERROR", null, null, 0, 0);
        }
        boolean pdf = fileName.toLowerCase().endsWith(".pdf");
        String text; // pdf가 아닌 파일에서 꺼낸 글자(모델에 그대로 보냄)
        String source; // 답의 숫자·단지명을 대조할 글자(띄어쓰기를 그대로 둔 것)
        try {
            text = pdf ? null : ApplyStatusFileReader.readText(Files.readAllBytes(file), fileName);
            source = pdf ? String.join("\n", textExtractor.extract(file).stream()
                    .map(NoticePdfTextExtractor.PageText::text).toList()) : text;
        } catch (IOException | RuntimeException e) {
            log.warn("신청현황 파일 읽기 실패: {}", e.getClass().getSimpleName());
            return new Outcome("REVIEW", null, null, 0, 0); // 깨진 파일은 다시 받아도 같으므로 확인 필요로 남긴다
        }
        boolean scanned = NoticeExtractService.compact(source).length() < MIN_TEXT_LENGTH; // 글자가 없는 파일
        if ((scanned && !pdf) || (!pdf && text.length() > MAX_TEXT_LENGTH)) {
            return new Outcome("REVIEW", null, null, 0, 0);
        }

        int inputTokens = 0;
        int outputTokens = 0;
        boolean callFailed = false;
        ApplyStatusExtraction first = null; // 스캔 pdf일 때 첫 모델의 답
        for (String model : List.of(NoticeExtractClient.FIRST_MODEL, NoticeExtractClient.RETRY_MODEL)) {
            try {
                NoticeExtractClient.ExtractAnswer answer = pdf
                        ? client.send(model, file, ApplyStatusPrompt.prompt(postTitle), ApplyStatusPrompt.schema())
                        : client.sendText(model, text, ApplyStatusPrompt.prompt(postTitle), ApplyStatusPrompt.schema());
                inputTokens += answer.inputTokens();
                outputTokens += answer.outputTokens();
                ApplyStatusExtraction extraction = jsonMapper.readValue(answer.text(), ApplyStatusExtraction.class);
                if (scanned) {
                    // 스캔한 pdf는 대조할 글자가 없다. 두 모델이 따로 읽은 숫자가 완전히 같을 때만 믿는다
                    if (!check(extraction, null, "").isEmpty()) {
                        break;
                    }
                    if (first == null) {
                        first = extraction;
                        continue;
                    }
                    if (sameNumbers(first, extraction)) {
                        return new Outcome("OK", extraction, "두 모델 일치", inputTokens, outputTokens);
                    }
                    break;
                }
                List<String> problems = check(extraction, source, NoticeExtractService.compact(postTitle));
                if (problems.isEmpty()) {
                    return new Outcome("OK", extraction, model, inputTokens, outputTokens);
                }
                log.info("신청현황 추출 검사 실패({}): {}", model, problems.size());
            } catch (HttpClientErrorException e) {
                // 400·413은 파일이 너무 크거나 읽을 수 없는 형식. 다시 보내도 같으므로 호출 실패로 치지 않고 확인 필요로 남긴다
                int status = e.getStatusCode().value();
                callFailed = callFailed || (status != 400 && status != 413);
                log.warn("신청현황 추출 요청 거절({}): {}", model, status);
            } catch (RestClientException | IOException e) { // 메시지에 요청 내용이 섞일 수 있어 종류 이름만 남김
                callFailed = true;
                log.warn("신청현황 추출 호출 실패({}): {}", model, e.getClass().getSimpleName());
            } catch (RuntimeException e) {
                log.warn("신청현황 추출 실패({}): {}", model, e.getClass().getSimpleName());
            }
        }
        return new Outcome(callFailed ? "ERROR" : "REVIEW", null, null, inputTokens, outputTokens);
    }

    // 두 답의 공고일과 줄이 순서까지 같은지(단지명·주택형은 공백 등을 떼고 비교)
    static boolean sameNumbers(ApplyStatusExtraction a, ApplyStatusExtraction b) {
        return java.util.Objects.equals(parseDate(a.announceDate()), parseDate(b.announceDate()))
                && keys(a).equals(keys(b));
    }

    private static List<String> keys(ApplyStatusExtraction extraction) {
        return extraction.rows().stream()
                .map(row -> NoticeExtractService.compact(row.complex()) + "|" + NoticeExtractService.compact(row.houseType())
                        + "|" + NoticeExtractService.compact(row.group()) + "|" + row.recruit() + "|" + row.applicants())
                .toList();
    }

    // 모델 답을 저장해도 되는지 검사. source는 파일 글자(띄어쓰기 그대로), compactTitle은 글 제목(공백 등을 뗀 것).
    // source가 null이면(스캔 pdf) 글자 대조는 건너뛰고 형식만 본다
    static List<String> check(ApplyStatusExtraction extraction, String source, String compactTitle) {
        List<String> problems = new ArrayList<>();
        String compactSource = source == null ? null : NoticeExtractService.compact(source);
        if (extraction.stage() == null || !ApplyStatusPrompt.STAGES.contains(extraction.stage())) {
            problems.add("단계를 알 수 없음: " + extraction.stage());
        }
        if (extraction.announceDate() != null && !extraction.announceDate().isBlank()) {
            LocalDate date = parseDate(extraction.announceDate());
            if (date == null) {
                problems.add("공고일 형식이 아님: " + extraction.announceDate());
            } else if (compactSource != null && !hasDate(compactSource + compactTitle, date)) {
                problems.add("파일과 제목에 없는 공고일: " + extraction.announceDate()); // 공고를 고르는 값이라 지어낸 날짜는 막는다
            }
        }
        if (extraction.rows() == null) {
            problems.add("줄 목록이 없음");
            return problems;
        }
        for (ApplyStatusExtraction.Row row : extraction.rows()) {
            String where = "(" + row.complex() + " " + row.houseType() + ")";
            String complex = NoticeExtractService.compact(row.complex());
            if (complex.isEmpty() || (compactSource != null
                    && !(compactSource.contains(complex) || compactTitle.contains(complex)))) {
                problems.add("파일과 제목에 없는 단지명 " + where);
            }
            if (row.houseType() == null || row.houseType().isBlank()) {
                problems.add("주택형이 빔 " + where);
            }
            if (row.applicants() == null || row.applicants() < 0
                    || (source != null && !hasNumber(source, row.applicants()))) {
                problems.add("파일에 없는 신청자 수 " + where + ": " + row.applicants());
            }
            if (row.recruit() == null || row.recruit() < -1
                    || (source != null && row.recruit() >= 0 && !hasNumber(source, row.recruit()))) {
                problems.add("파일에 없는 모집 인원 " + where + ": " + row.recruit());
            }
        }
        return problems;
    }

    // 숫자가 파일 글자에 그대로(1081) 또는 쉼표를 넣어(1,081) 따로 떨어진 숫자로 적혀 있는지.
    // "90 478"의 47이나 "1,081"의 81처럼 다른 숫자의 일부인 자리는 치지 않는다
    private static boolean hasNumber(String source, int number) {
        String plain = String.valueOf(number);
        String grouped = String.format("%,d", number);
        return Pattern.compile("(?<![\\d,.])(?:" + plain + "|" + grouped + ")(?!\\d|[,.]\\d)").matcher(source).find();
    }

    // 날짜의 월·일이 글자에 적혀 있는지: 11.16, 11.6, 11월16일, 11-16, 11/16, 1116 모양
    private static boolean hasDate(String compactText, LocalDate date) {
        for (String month : List.of(String.valueOf(date.getMonthValue()), String.format("%02d", date.getMonthValue()))) {
            for (String day : List.of(String.valueOf(date.getDayOfMonth()), String.format("%02d", date.getDayOfMonth()))) {
                for (String form : List.of(month + "." + day, month + "월" + day + "일", month + "-" + day, month + "/" + day)) {
                    if (compactText.contains(form)) {
                        return true;
                    }
                }
            }
        }
        return compactText.contains(String.format("%02d%02d", date.getMonthValue(), date.getDayOfMonth()));
    }

    // YYYY-MM-DD가 아니거나 터무니없는 날짜면 null
    static LocalDate parseDate(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            LocalDate date = LocalDate.parse(text.strip());
            return date.getYear() < 2000 || date.isAfter(LocalDate.now().plusDays(1)) ? null : date;
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
