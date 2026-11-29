package com.example.zipfit.service;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.example.zipfit.client.NoticeExtractClient;
import com.example.zipfit.constant.NoticeExtractStatus;
import com.example.zipfit.repository.NoticeExtractRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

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
        if (tryOnce(noticeId, pdf, NoticeExtractClient.FIRST_MODEL, "FIRST")) return;
        if (tryOnce(noticeId, pdf, NoticeExtractClient.RETRY_MODEL, "RETRY")) return;
        repository.updateNotice(noticeId, null, null, NoticeExtractStatus.REVIEW_REQUIRED.name()); // 둘 다 실패
    }

    // 한 모델로 추출하고 저장까지, 검증까지 통과하면 true
    private boolean tryOnce(long noticeId, Path pdf, String model, String stage) {
        try {
            NoticeExtractService.ExtractResult result = extractService.extractOnce(model, pdf);
            if (result == null) { // 이미지 pdf, API는 부르지 않음
                keepRunLog(noticeId, stage, model, "SKIP 글자를 읽을 수 없는 PDF");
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
            return false;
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
