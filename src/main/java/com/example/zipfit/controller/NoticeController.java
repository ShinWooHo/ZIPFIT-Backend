package com.example.zipfit.controller;

import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.dto.input.ExtraQuestionResponse;
import com.example.zipfit.dto.notice.NoticeDetailResponseDto;
import com.example.zipfit.dto.notice.NoticePageResponseDto;
import com.example.zipfit.dto.notice.NoticeRulesResponseDto;
import com.example.zipfit.dto.notice.RegionCountResponseDto;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.service.ExtraQuestionService;
import com.example.zipfit.service.NoticeService;
import com.example.zipfit.util.ResponseUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;

import java.util.List;

/**
 * 공고 API. 목록·상세·자격 조건·지역별 수(#7~#10)와 공고별 추가 질문 조회
 * 로그인한 사용자만 호출 가능
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/notices")
public class NoticeController {
    private final ExtraQuestionService extraQuestionService;
    private final NoticeService noticeService;

    // #7 공고 목록. 유형, 지역은 선택이고 page는 1부터 시작
    @GetMapping
    public ResponseEntity<ApiResponse<NoticePageResponseDto>> getNoticeList(
            @RequestParam(name = "supplyType", required = false) String supplyType,
            @RequestParam(name = "region", required = false) String region,
            @RequestParam(name = "includeClosed", defaultValue = "false") boolean includeClosed,
            @RequestParam(name = "page", defaultValue = "1") @Min(1) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(50) int size
    ) {
        return ResponseUtil.success(
                SuccessCode.NOTICE_LIST_FETCHED,
                noticeService.getNoticeList(supplyType, region, includeClosed, page, size)
        );
    }

    // #8 공고 상세. 공급정보·첨부·정정공고 번호 포함
    @GetMapping("/{noticeId}")
    public ResponseEntity<ApiResponse<NoticeDetailResponseDto>> getNoticeDetail(
            @PathVariable("noticeId")
            @Positive Long noticeId
    ) {
        return ResponseUtil.success(
                SuccessCode.NOTICE_DETAIL_FETCHED,
                noticeService.getNoticeDetail(noticeId)
        );
    }

    // #9 공고 자격 조건. 조건마다 원문 근거 문구와 쪽수 포함
    @GetMapping("/{noticeId}/rules")
    public ResponseEntity<ApiResponse<NoticeRulesResponseDto>> getNoticeRules(
            @PathVariable("noticeId")
            @Positive Long noticeId
    ) {
        return ResponseUtil.success(
                SuccessCode.NOTICE_RULES_FETCHED,
                noticeService.getNoticeRules(noticeId)
        );
    }

    // #10 지역별 공고 수. 유형은 선택
    // 주소가 /notices/{noticeId}와 겹쳐 보이지만, 스프링은 글자가 정확히 맞는 주소를 먼저 고른다
    @GetMapping("/region-counts")
    public ResponseEntity<ApiResponse<List<RegionCountResponseDto>>> getRegionCounts(
            @RequestParam(name = "supplyType", required = false) String supplyType
    ) {
        return ResponseUtil.success(
                SuccessCode.NOTICE_REGION_COUNTS_FETCHED,
                noticeService.getRegionCounts(supplyType)
        );
    }

    // 공고별 추가 질문 (팀원 작성)
    @GetMapping("/{noticeId}/extra-questions")
    public ResponseEntity<ApiResponse<List<ExtraQuestionResponse>>> getExtraQuestions(
            // 주소의 {noticeId} 자리에 들어온 문자열이다. GET 요청 본문은 필요 없다.
            @PathVariable("noticeId") String noticeId
    ) {
        long id;
        try {
            // DB의 공고 번호와 비교할 수 있도록 주소에서 받은 문자열을 정수로 바꾼다.
            id = Long.parseLong(noticeId);
        } catch (NumberFormatException e) {
            // 문자나 long 범위를 넘는 값은 공통 오류 처리에서 HTTP 400으로 응답한다.
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        // 공고 번호는 양수만 받는다.
        if (id < 1) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        return ResponseUtil.success(SuccessCode.EXTRA_QUESTIONS_FETCHED, extraQuestionService.findByNoticeId(id));
    }
}