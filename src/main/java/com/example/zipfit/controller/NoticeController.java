package com.example.zipfit.controller;

import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.dto.notice.NoticePageResponseDto;
import com.example.zipfit.service.NoticeService;
import com.example.zipfit.util.ResponseUtil;
import com.example.zipfit.dto.notice.NoticeDetailResponseDto;
import org.springframework.web.bind.annotation.PathVariable;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 공고조회 API(#7~10)에서 요청을 받는다.
 * 로그인한 사용자만 호출 가능
 */

@RestController
@RequiredArgsConstructor
public class NoticeController {
    private final NoticeService noticeService;

    // #7 공고 목록. 유형, 지역은 선택이고 page는 1부터 시작
    @GetMapping("/notices")
    public ResponseEntity<ApiResponse<NoticePageResponseDto>>getNoticeList(
            @RequestParam(name = "supplyType", required = false) String supplyType,

            @RequestParam(name = "region", required = false) String region,

            @RequestParam(name = "page", defaultValue = "1") int page,

            @RequestParam(name = "size", defaultValue = "20") int size
    ){
        return ResponseUtil.success(
                SuccessCode.NOTICE_LIST_FETCHED,

                noticeService.getNoticeList(supplyType, region, page, size)
        );
    }

    // #8 공고 상세. 공급정보·첨부·정정공고 번호 포함
    @GetMapping("/notices/{noticeId}")
    public ResponseEntity<ApiResponse<NoticeDetailResponseDto>> getNoticeDetail(
            @PathVariable("noticeId") Long noticeId
    ) {
        return ResponseUtil.success(
                SuccessCode.NOTICE_DETAIL_FETCHED,
                noticeService.getNoticeDetail(noticeId)
        );
    }
}