package com.example.zipfit.controller;

import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.service.NoticeDeadlineJob;
import com.example.zipfit.util.ResponseUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자용 접수 마감 시각 읽기. 받아 둔 공고문 pdf에서 인터넷 접수 마감 시각을 읽어 공고에 저장한다.
 * 스케줄러가 켜져 있으면 "PDF 받기" 다음에 자동으로 돌고, 이 주소는 손으로 돌릴 때 쓴다
 */
@RestController
@RequiredArgsConstructor
public class NoticeDeadlineController {
    private final NoticeDeadlineJob noticeDeadlineJob;

    // 접수마감 전 공고를 모두 다시 읽는다 (Claude 호출 없음, 여러 번 돌려도 결과가 같음)
    // 주소가 /admin으로 시작해 관리자만 호출할 수 있다
    @PostMapping("/admin/notices/deadlines/read")
    public ResponseEntity<ApiResponse<NoticeDeadlineJob.Summary>> readDeadlines() {
        return ResponseUtil.success(SuccessCode.NOTICE_DEADLINES_READ, noticeDeadlineJob.readOpen());
    }
}
