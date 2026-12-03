package com.example.zipfit.service;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.example.zipfit.client.NoticeExtractClient;
import com.example.zipfit.constant.NoticeExtractStatus;
import com.example.zipfit.repository.NoticeExtractRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class NoticeExtractRunner { // haiku → 실패하면 sonnet → 그래도 안 되면 확인 필요
    // 기획안의 판정 대상 유형(AIS_TP_CD): 국민임대, 행복주택, 전세임대, 매입임대, 행복주택(신혼희망), 통합공공임대, 통합공공임대(신혼희망)
    // 일괄 추출은 이 유형만 돌린다. 토지·상가·분양·영구임대 등은 대상이 아니다.
    public static final List<String> TARGET_AIS_TYPES = List.of("07", "10", "17", "26", "42", "48", "51");

    private final NoticeExtractService extractService;
    private final NoticeExtractRepository repository;

    @Value("${zipfit.lh-file-download.directory:./data/private/lh-notice-files}") // pdf와 같은 비공개 폴더
    private String privateDirectory;

    public void run(long noticeId, Path pdf) {
        boolean shNotice = repository.isShNotice(noticeId);
        if (tryOnce(noticeId, pdf, NoticeExtractClient.FIRST_MODEL, "FIRST", shNotice)) return;
        if (tryOnce(noticeId, pdf, NoticeExtractClient.RETRY_MODEL, "RETRY", shNotice)) return;
        repository.updateNotice(noticeId, null, null, NoticeExtractStatus.REVIEW_REQUIRED.name()); // 둘 다 실패
    }

    // 한 모델로 추출하고 저장까지, 검증까지 통과하면 true
    private boolean tryOnce(long noticeId, Path pdf, String model, String stage, boolean shNotice) {
        NoticeExtractService.ExtractResult result = null;
        try {
            result = shNotice ? extractService.extractOnce(model, pdf, true) : extractService.extractOnce(model, pdf);
            if (result == null) { // 이미지 pdf, API는 부르지 않음
                keepRunLog(noticeId, stage, model, "SKIP 글자를 읽을 수 없는 PDF");
                recordFailure(noticeId, model, stage, null, "PDF에서 읽을 수 있는 텍스트가 없습니다.");
                return false;
            }
            keepAnswer(noticeId, stage, result.rawJson());
            NoticeExtractService.SaveResult saved = extractService.save(noticeId, model, stage, result);
            keepRunLog(noticeId, stage, model, (saved.passed() ? "PASS" : "FAIL")
                    + " | 소득: " + saved.incomeSummary()
                    + " | 신청 방법: " + (saved.applyMethod() == null ? "못 잡음" : saved.applyMethod())
                    + (saved.notFound().isEmpty() ? "" : " | 근거 문구 불일치 " + saved.notFound())
                    + (saved.problems().isEmpty() ? "" : " | 규칙 검사 " + saved.problems()));
            return saved.passed(); // 검증 실패면 false → 다음 모델
        } catch (Exception e) {
            log.warn("공고 {} {} 추출 실패: {} {}", noticeId, stage, e.getClass().getSimpleName(), e.getMessage());
            keepRunLog(noticeId, stage, model, "ERROR " + e.getClass().getSimpleName());
            recordFailure(noticeId, model, stage, result, failureReason(e, result != null));
            return false;
        }
    }

    // 원본 예외 대신 관리자에게 보여줄 실패 사유를 고른다.
    private String failureReason(Exception error, boolean extracted) {
        if (error instanceof DataIntegrityViolationException violation) {
            String cause = violation.getMostSpecificCause().getMessage();
            if (cause != null && cause.contains("fk_eligibility_rule_rule_field")) {
                return "추출된 조건 코드가 기준 정보(rule_field)에 등록되어 있지 않아 저장에 실패했습니다.";
            }
            return "조건 저장 중 DB 제약조건 위반이 발생했습니다.";
        }
        if (error instanceof RestClientException) {
            return "AI 추출 요청에 실패했습니다.";
        }
        return extracted ? "추출 결과 검증 또는 DB 저장에 실패했습니다."
                : "PDF 읽기 또는 AI 응답 처리에 실패했습니다.";
    }

    // save()가 실패하면 그 트랜잭션이 롤백된 뒤 실행 실패를 별도로 기록한다.
    private void recordFailure(long noticeId, String model, String stage,
                               NoticeExtractService.ExtractResult result, String reason) {
        try {
            repository.insertRun(noticeId, model, stage, "FAIL",
                    result == null ? null : result.inputTokens(),
                    result == null ? null : result.outputTokens(), reason);
        } catch (Exception e) {
            log.warn("공고 {} {} DB 실행 기록 저장 실패: {}", noticeId, stage, e.getClass().getSimpleName());
        }
    }

    // 실행마다 통과 여부와 실패 이유를 한 줄씩 남김 (콘솔 로그는 앱을 다시 켜면 사라져서)
    private void keepRunLog(long noticeId, String stage, String model, String line) {
        try {
            Path directory = Path.of(privateDirectory, "extract-json").toAbsolutePath().normalize();
            Files.createDirectories(directory);
            Files.writeString(directory.resolve("runs.log"),
                    java.time.LocalDateTime.now().withNano(0) + " 공고 " + noticeId + " " + stage + " " + model
                            + " " + line + System.lineSeparator(),
                    StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE,
                    java.nio.file.StandardOpenOption.APPEND);
        } catch (Exception e) { // 기록을 못 남겨도 추출은 계속함
            log.warn("공고 {} {} 실행 기록 저장 실패: {}", noticeId, stage, e.getClass().getSimpleName());
        }
    }

    // 모델 답 원본을 파일로 남김. 저장 규칙을 바꿔도 API를 다시 부르지 않고 다시 처리할 수 있게
    private void keepAnswer(long noticeId, String stage, String rawJson) {
        try {
            Path directory = Path.of(privateDirectory, "extract-json").toAbsolutePath().normalize();
            Files.createDirectories(directory);
            Files.writeString(directory.resolve("notice-" + noticeId + "-" + stage + ".json"),
                    rawJson, StandardCharsets.UTF_8);
        } catch (Exception e) { // 파일을 못 남겨도 추출은 계속함
            log.warn("공고 {} {} 답 원본 저장 실패: {}", noticeId, stage, e.getClass().getSimpleName());
        }
    }
}
