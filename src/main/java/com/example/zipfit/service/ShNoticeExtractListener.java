package com.example.zipfit.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class ShNoticeExtractListener {

    private final NoticeExtractRunner extractRunner;

    @Async // 등록 요청과 따로 돌림 (AsyncConfig)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT) // 공고 · 파일 저장이 확정된 뒤에만
    public void extract(ShNoticeUploadedEvent event) {
        log.info("SH 공고 {} AI 추출 시작", event.noticeId());
        extractRunner.run(event.noticeId(), event.pdf());
        log.info("SH 공고 {} AI 추출 끝", event.noticeId());
    }
}
