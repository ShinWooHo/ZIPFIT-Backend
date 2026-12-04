package com.example.zipfit.controller;

import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.dto.notice.NoticeRankRequestDto;
import com.example.zipfit.dto.notice.NoticeRankResponseDto;
import com.example.zipfit.service.NoticeRankJob;
import com.example.zipfit.service.NoticeRankService;
import com.example.zipfit.util.ResponseUtil;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 공고 선정 순위 API. 공고문의 순위 기준과 단지·주택형별 내 순위 조회, 관리자용 순위 추출 실행.
 * 순위는 신청 자격이 아니라 당첨 우선순위라서 자격 조건(#9)·판정 API와 따로 둔다
 */
@RestController
@RequiredArgsConstructor
public class NoticeRankController {
    private final NoticeRankService noticeRankService;
    private final NoticeRankJob noticeRankJob;

    // 공고 선정 순위. 공고문의 순위 기준과, 보낸 거주지·청약 납입 횟수로 계산한 단지·주택형별 내 순위
    // 조회지만 거주지가 주소(쿼리)에 남지 않게 POST 본문으로 받는다. 본문은 비워 보내도 된다
    @PostMapping("/notices/{noticeId}/ranks")
    public ResponseEntity<ApiResponse<NoticeRankResponseDto>> getNoticeRanks(
            @PathVariable("noticeId")
            @Positive Long noticeId,
            @RequestBody(required = false) @Valid NoticeRankRequestDto request
    ) {
        return ResponseUtil.success(
                SuccessCode.NOTICE_RANKS_FETCHED,
                noticeRankService.getRanks(noticeId, request)
        );
    }

    // 조건 추출이 끝난 공고 중 선정 순위를 아직 뽑지 않은 것을 limit건까지 추출한다 (공고 1건마다 Claude 호출 비용이 듦)
    // 주소가 /admin으로 시작해 관리자만 호출할 수 있다
    @PostMapping("/admin/notices/ranks/extract")
    public ResponseEntity<ApiResponse<NoticeRankJob.Summary>> extractRanks(
            @RequestParam(name = "limit", defaultValue = "5") @Min(1) @Max(50) int limit
    ) {
        return ResponseUtil.success(SuccessCode.NOTICE_RANKS_EXTRACTED, noticeRankJob.runPending(limit));
    }
}
