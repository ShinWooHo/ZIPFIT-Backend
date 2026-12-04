package com.example.zipfit.controller;

import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.dto.notice.NoticeApplyStatusResponseDto;
import com.example.zipfit.service.ApplyStatusJob;
import com.example.zipfit.service.ApplyStatusService;
import com.example.zipfit.util.ResponseUtil;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 공고 신청현황 API. LH 공지사항에 올라온 신청(접수)현황 숫자 조회와, 관리자용 수집 실행.
 * 실시간 경쟁률이 아니라 LH가 글을 올린 시점의 숫자다
 */
@RestController
@RequiredArgsConstructor
public class NoticeApplyStatusController {
    private final ApplyStatusService applyStatusService;
    private final ApplyStatusJob applyStatusJob;

    // 공고 신청현황. 단지·주택형별 모집 인원, 신청자 수, 신청자 수 ÷ 모집 인원
    @GetMapping("/notices/{noticeId}/apply-status")
    public ResponseEntity<ApiResponse<NoticeApplyStatusResponseDto>> getApplyStatus(
            @PathVariable("noticeId")
            @Positive Long noticeId
    ) {
        return ResponseUtil.success(SuccessCode.NOTICE_APPLY_STATUS_FETCHED, applyStatusService.getStatus(noticeId));
    }

    // 최근 days일 동안 LH 공지사항에 올라온 신청현황 글 중 아직 처리하지 않은 것을 limit건까지 받아 공고에 붙인다
    // 글 1건마다 LH 요청 2번과 Claude 호출이 들어간다. 주소가 /admin으로 시작해 관리자만 호출할 수 있다
    @PostMapping("/admin/notices/apply-status/collect")
    public ResponseEntity<ApiResponse<ApplyStatusJob.Summary>> collectApplyStatus(
            @RequestParam(name = "days", defaultValue = "14") @Min(1) @Max(31) int days,
            @RequestParam(name = "limit", defaultValue = "10") @Min(1) @Max(50) int limit
    ) {
        return ResponseUtil.success(SuccessCode.NOTICE_APPLY_STATUS_COLLECTED, applyStatusJob.collect(days, limit));
    }
}
