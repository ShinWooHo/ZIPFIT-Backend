package com.example.zipfit.service;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import com.example.zipfit.domain.NoticeFile;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.NoticeFileRepository;
import com.example.zipfit.repository.NoticeRankRepository;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class NoticeRankJob { // 조건 추출이 끝난 공고의 선정 순위를 차례로 추출 (공고 1건마다 클로드 호출 비용이 듦)
    // 순위를 뽑는 유형(AIS_TP_CD): 조건을 추출하는 유형 전부(국민임대 07, 행복주택 10·42, 전세임대 17, 매입임대 26,
    // 통합공공임대 48, 51). 국민임대는 거주지·납입 횟수로 순위가 갈리고, 나머지는 계층별 거주지나 신분 기준이 많다
    public static final List<String> TARGET_AIS_TYPES = List.of("07", "10", "17", "26", "42", "48", "51");

    private final NoticeRankRepository rankRepository;
    private final NoticeFileRepository noticeFileRepository;
    private final NoticeRankExtractService extractService;

    // 처리 결과 요약: 건수와 토큰 사용량
    public record Summary(int done, int passed, int review, int error, long inputTokens, long outputTokens) {
    }

    private final AtomicBoolean running = new AtomicBoolean(); // 같은 공고를 동시에 두 번 추출해 비용이 두 배로 들지 않게

    // 아직 순위를 뽑지 않은 공고를 limit건까지 추출. 이미 돌고 있으면 409
    public Summary runPending(int limit) {
        if (!running.compareAndSet(false, true)) {
            throw new BusinessException(ErrorCode.NOTICE_RANK_EXTRACT_RUNNING);
        }
        try {
            return extractPending(limit);
        } finally {
            running.set(false);
        }
    }

    private Summary extractPending(int limit) {
        int done = 0;
        int passed = 0;
        int review = 0;
        int error = 0;
        long inputTokens = 0;
        long outputTokens = 0;
        for (Long noticeId : rankRepository.findNoticeIdsToExtract(TARGET_AIS_TYPES, limit)) {
            List<NoticeFile> pdfs = pickPdfs(noticeFileRepository.findByNoticeIdOrderByIdAsc(noticeId));
            if (pdfs.isEmpty()) {
                log.warn("공고 {} 순위 추출 건너뜀: 받아 둔 공고문 pdf 없음", noticeId);
                continue;
            }
            NoticeRankExtractService.Outcome outcome;
            try {
                outcome = extractService.run(noticeId,
                        pdfs.stream().map(pdf -> Path.of(pdf.getServerPath())).toList());
            } catch (RuntimeException e) { // DB 저장 실패 등. 이 공고만 실패로 세고 나머지는 계속한다
                log.warn("공고 {} 순위 추출 중단: {}", noticeId, e.getClass().getSimpleName());
                outcome = new NoticeRankExtractService.Outcome("ERROR", 0, 0);
            }
            done++;
            switch (outcome.result()) {
                case "PASS" -> passed++;
                case "REVIEW" -> review++;
                default -> error++;
            }
            inputTokens += outcome.inputTokens();
            outputTokens += outcome.outputTokens();
            log.info("순위 추출 {}건째 공고 {} {}", done, noticeId, outcome.result());
        }
        return new Summary(done, passed, review, error, inputTokens, outputTokens);
    }

    static final int MAX_PDFS = 3; // 한 번에 보낼 공고문 수. 요청 크기 한도(32MB·600쪽) 안에 들게 넉넉히 낮게 잡음

    // 읽을 pdf 고르기. 보통은 조건 추출과 같은 하나: 요약본이 아닌 것 > 정정공고문 > 나중에 올라온 것.
    // 단지별로 공고문이 따로 붙은 공고(요약본이 아닌 공고문만 여럿)는 전부 읽는다. 하나만 읽으면 다른 단지의 순위가 빠진다.
    // 정정공고문이 섞여 있으면 고치기 전 공고문과 같이 읽지 않게 하나만 고른다
    static List<NoticeFile> pickPdfs(List<NoticeFile> files) {
        List<NoticeFile> stored = files.stream()
                .filter(file -> LhNoticeFileDownloadService.PDF_ROLES.contains(file.getFileRole()))
                .filter(file -> file.getServerPath() != null)
                .toList();
        List<NoticeFile> full = stored.stream().filter(file -> !NoticeExtractJob.isSummary(file)).toList();
        boolean plainOnly = full.stream().noneMatch(NoticeExtractJob::isCorrection);
        if (plainOnly && full.size() > 1 && full.size() <= MAX_PDFS) {
            return full;
        }
        return stored.stream().reduce(NoticeExtractJob::better).map(List::of).orElse(List.of());
    }
}
