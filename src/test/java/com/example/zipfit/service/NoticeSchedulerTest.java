package com.example.zipfit.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

class NoticeSchedulerTest { // 예약 실행이 단계를 순서대로 부르고, 한 단계가 실패해도 계속하는지 확인

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 28, 9, 0);

    private NoticeCollectService collectService;
    private NoticeCollectJob collectJob;
    private LhNoticeFileDownloadService downloadService;
    private NoticeExtractJob extractJob;
    private ShNoticeCollectService shCollectService;
    private NoticeDeadlineJob deadlineJob;
    private NoticeScheduler scheduler;

    @BeforeEach
    void setUp() {
        collectService = mock(NoticeCollectService.class);
        collectJob = mock(NoticeCollectJob.class);
        downloadService = mock(LhNoticeFileDownloadService.class);
        extractJob = mock(NoticeExtractJob.class);
        shCollectService = mock(ShNoticeCollectService.class);
        scheduler = new NoticeScheduler(collectService, collectJob, downloadService, extractJob, shCollectService);
        deadlineJob = mock(NoticeDeadlineJob.class);
        scheduler = new NoticeScheduler(collectService, collectJob, downloadService, extractJob, deadlineJob);
        ReflectionTestUtils.setField(scheduler, "limit", 10);
    }

    @Test
    void 마감_처리_후_SH를_LH보다_먼저_수집하고_추출한다() {
        scheduler.run(NOW);

        InOrder order = inOrder(collectService, collectJob, downloadService, extractJob, shCollectService);
        InOrder order = inOrder(collectService, collectJob, downloadService, extractJob, deadlineJob);
        order.verify(collectService).closeExpired(NOW);
        order.verify(shCollectService).collect(10);
        order.verify(extractJob).runPendingSh(10);
        order.verify(collectService).collect("20251128", "20261128", "06", "공고중"); // 게시일 기간은 최근 1년
        order.verify(collectService).collect("20251128", "20261128", "39", "정정공고중");
        order.verify(collectJob).collectOpenTargetSupplies(10); // 공급정보가 먼저 있어야 상세에서 소재지를 채움
        order.verify(collectJob).collectOpenTargetDetails(10);
        order.verify(collectService).linkCorrections();
        order.verify(downloadService).downloadPendingTargets(0, 10);
        order.verify(deadlineJob).readOpen(); // 공고문을 받은 다음에 읽음
        order.verify(extractJob).runPending(10);
    }

    @Test
    void 접수마감이_아닌_상태만_유형마다_받는다() {
        scheduler.run(NOW);

        // 공고유형 3개(06, 13, 39) x 상태 3개(공고중, 접수중, 정정공고중)
        verify(collectService, times(9)).collect(anyString(), anyString(), anyString(), anyString());
        verify(collectService, times(0)).collect(anyString(), anyString(), anyString(), eq("접수마감"));
    }

    @Test
    void 한_단계가_실패해도_나머지는_계속한다() {
        when(collectService.collect(any(), any(), any(), any())).thenThrow(new IllegalStateException("LH 실패"));
        when(collectJob.collectOpenTargetDetails(10)).thenThrow(new IllegalStateException("상세 실패"));

        scheduler.run(NOW);

        verify(collectJob).collectOpenTargetSupplies(10);
        verify(downloadService).downloadPendingTargets(0, 10);
        verify(extractJob).runPending(10);
        verify(shCollectService).collect(10);
        verify(extractJob).runPendingSh(10);
    }
}
