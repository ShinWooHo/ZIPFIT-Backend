package com.example.zipfit.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 접수마감이 아닌 대상 유형 공고를 주기적으로 수집 → 신청현황 수집 → PDF 받기 → 조건 추출.
 * zipfit.notice-schedule.enabled=true일 때만 돈다 (환경변수로는 ZIPFIT_NOTICE_SCHEDULE_ENABLED=true).
 * 한 번에 limit건씩만 받고 추출한다. 기본 1시간마다 50건이면 하루 최대 1,200건.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "zipfit.notice-schedule.enabled", havingValue = "true")
public class NoticeScheduler {
    // 대상 유형이 속한 LH 공고유형: 06 임대주택, 13 매입·전세임대, 39 신혼희망타운
    static final List<String> UPPER_TYPES = List.of("06", "13", "39");
    // 접수마감이 아닌 공고 상태. LH 목록은 상태를 하나씩만 받아서 상태마다 따로 부른다
    static final List<String> OPEN_STATUSES = List.of("공고중", "접수중", "정정공고중");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    // 신청현황: 최근 7일 글을 보고(LH 목록 요청 1번), 한 번 돌 때 새 글을 10건까지만 처리한다(글 1건마다 Claude 호출)
    static final int APPLY_STATUS_DAYS = 7;
    static final int APPLY_STATUS_LIMIT = 10;

    private final NoticeCollectService collectService;
    private final NoticeCollectJob collectJob;
    private final LhNoticeFileDownloadService downloadService;
    private final NoticeExtractJob extractJob;
    private final ShNoticeCollectService shCollectService;
    private final NoticeDeadlineJob deadlineJob;
    private final ApplyStatusJob applyStatusJob;

    @Value("${zipfit.notice-schedule.limit:50}") // 한 번 돌 때 받고 추출할 최대 건수
    private int limit;

    // 앞 실행이 끝난 뒤 delay만큼 쉬고 다시 돈다 (겹쳐 돌지 않음)
    @Scheduled(initialDelayString = "${zipfit.notice-schedule.initial-delay:PT1M}",
            fixedDelayString = "${zipfit.notice-schedule.delay:PT1H}")
    public void run() {
        run(LocalDateTime.now());
    }

    // 한 단계가 실패해도 다음 단계는 계속한다
    void run(LocalDateTime now) {
        String end = now.format(DATE);
        String start = now.minusYears(1).format(DATE); // LH 목록은 게시일 기간을 1년까지만 받음

        step("마감일 지난 공고 닫기", () -> log.info("접수마감으로 바꾼 공고 {}건", collectService.closeExpired(now)));
        // 오래 걸리는 LH 수집·추출을 기다리지 않도록 SH를 먼저 처리한다.
        step("SH 모집 공고 수집", () -> log.info("SH 모집 공고 등록 {}건", shCollectService.collect(limit)));
        step("SH 조건·상세정보 추출", () -> log.info("SH 공고 추출 {}건", extractJob.runPendingSh(limit)));
        for (String type : UPPER_TYPES) {
            for (String status : OPEN_STATUSES) {
                step("목록 수집 " + type + " " + status, () -> collectService.collect(start, end, type, status));
            }
        }
        // 공급정보를 먼저 받아야 같은 회차의 상세 수집에서 단지 주소(소재지)를 채울 수 있음
        step("공급정보 수집", () -> log.info("공급정보 수집 {}건", collectJob.collectOpenTargetSupplies(limit)));
        step("상세 수집", () -> log.info("상세 수집 {}건", collectJob.collectOpenTargetDetails(limit)));
        step("정정공고 연결", collectService::linkCorrections);
        // LH 공지사항의 신청현황 글을 공고에 붙임. 단지명으로 공고를 찾으므로 공급정보·상세 수집 뒤에 둔다
        // 이미 처리한 글은 건너뛰어서, 새 글이 없는 회차는 LH 목록 요청 1번으로 끝난다
        step("신청현황 수집", () -> {
            ApplyStatusJob.Summary summary = applyStatusJob.collect(APPLY_STATUS_DAYS, APPLY_STATUS_LIMIT);
            log.info("신청현황 글 처리 {}건 (공고에 붙인 줄 {})", summary.processed(), summary.rows());
        });
        step("PDF 받기", () -> downloadService.downloadPendingTargets(0, limit));
        step("마감 시각 읽기", deadlineJob::readOpen); // 받은 공고문에서 인터넷 접수 마감 시각을 읽음 (비용 없음)
        step("조건 추출", () -> log.info("추출 {}건", extractJob.runPending(limit)));
    }

    private void step(String name, Runnable work) {
        try {
            work.run();
        } catch (Exception e) { // 메시지에 요청 주소(키 포함)가 섞일 수 있어 에러 종류 이름만 남김
            log.warn("예약 실행 [{}] 실패: {}", name, e.getClass().getSimpleName());
        }
    }
}
