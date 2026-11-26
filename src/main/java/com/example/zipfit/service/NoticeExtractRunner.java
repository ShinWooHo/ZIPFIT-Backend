package com.example.zipfit.service;

import java.nio.file.Path;

import com.example.zipfit.client.NoticeExtractClient;
import com.example.zipfit.constant.NoticeExtractStatus;
import com.example.zipfit.repository.NoticeExtractRepository;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class NoticeExtractRunner { // haiku → 실패하면 sonnet → 그래도 안 되면 확인 필요
    private final NoticeExtractService extractService;
    private final NoticeExtractRepository repository;

    public void run(long noticeId, Path pdf) {
        if (tryOnce(noticeId, pdf, NoticeExtractClient.FIRST_MODEL, "FIRST")) return;
        if (tryOnce(noticeId, pdf, NoticeExtractClient.RETRY_MODEL, "RETRY")) return;
        repository.updateNotice(noticeId, null, NoticeExtractStatus.REVIEW_REQUIRED.name()); // 둘 다 실패
    }

    // 한 모델로 추출하고 저장까지, 검증까지 통과하면 true
    private boolean tryOnce(long noticeId, Path pdf, String model, String stage) {
        try {
            NoticeExtractService.ExtractResult result = extractService.extractOnce(model, pdf);
            if (result == null) return false; // 이미지 pdf, API는 부르지 않음
            return extractService.save(noticeId, model, stage, result); // 검증 실패면 false → 다음 모델
        } catch (Exception e) {
            log.warn("공고 {} {} 추출 실패: {} {}", noticeId, stage, e.getClass().getSimpleName(), e.getMessage());
            return false;
        }
    }
}