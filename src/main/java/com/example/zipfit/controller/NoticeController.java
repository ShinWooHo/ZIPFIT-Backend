package com.example.zipfit.controller;

import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.dto.input.ExtraQuestionResponse;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.service.ExtraQuestionService;
import com.example.zipfit.util.ResponseUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * [GET] 추가질문 조회 API의 시작점이다. 예를 들어 화면에서 GET /notices/123/extra-questions를 보내면
 * 여기서 공고 번호 123(DB_번호 : AUTO_INCREMENT)을 받아 ExtraQuestionService.findByNoticeId()에 넘긴다.
 * 서비스가 돌려준 질문 목록은 공통 응답의 data에 담겨 화면으로 돌아간다.
 * 화면에서 질문에 답하면 그 값은 공고의 최종 판정 API의 요청으로 보낼 수 있다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/notices")
public class NoticeController {
    private final ExtraQuestionService extraQuestionService;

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
        // 다음은 ExtraQuestionService의 findByNoticeId()를 보면 된다. 공고 번호를 받아 질문 목록을 조회한다.
        // 질문 목록이 돌아오면 ResponseUtil이 HTTP 200 응답의 data에 담아 프런트로 보낸다.
        return ResponseUtil.success(SuccessCode.EXTRA_QUESTIONS_FETCHED, extraQuestionService.findByNoticeId(id));
    }
}
