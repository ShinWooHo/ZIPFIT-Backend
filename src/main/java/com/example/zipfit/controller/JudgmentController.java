package com.example.zipfit.controller;

import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.dto.judgment.FinalJudgmentRequest;
import com.example.zipfit.dto.judgment.FinalJudgmentResponse;
import com.example.zipfit.dto.judgment.JudgmentSummary;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.jwt.JwtPrincipal;
import com.example.zipfit.service.JudgmentService;
import com.example.zipfit.util.ResponseUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 15번 전체 공고 판정 조회의 HTTP 요청을 받는다.
@RestController
// 판정 서비스를 생성자 주입으로 받는다.
@RequiredArgsConstructor
public class JudgmentController {
    // 조회와 판정은 서비스에 맡긴다.
    private final JudgmentService judgmentService;

    // GET /judgments 요청을 공고 판정 목록 조회로 연결한다.
    @GetMapping("/judgments")
    public ResponseEntity<ApiResponse<List<JudgmentSummary>>> getJudgments(
            // 인증 필터가 확인한 로그인 회원을 사용한다.
            @AuthenticationPrincipal JwtPrincipal principal
    ) {
        // 인증된 회원 번호로 조회하고 결과를 기존 공통 응답의 data에 담는다.
        return ResponseUtil.success(SuccessCode.JUDGMENTS_FETCHED, judgmentService.findAll(principal.userId()));
    }

    // 16번(추가 질문 사항을 포함한 판정 api) 시작점이다. 13번(추가 질문 사항 api)이 돌려준 inputCode와 답변을 같은 공고 번호로 받는다.
    @PostMapping("/notices/{noticeId}/judgment")
    public ResponseEntity<ApiResponse<FinalJudgmentResponse>> judgeNotice(
            @AuthenticationPrincipal JwtPrincipal principal,
            @PathVariable("noticeId") String noticeId,
            @RequestBody FinalJudgmentRequest request
    ) {
        // 13번과 같은 방식으로 공고 번호를 검사해 변환 오류도 공통 400 형식으로 보낸다.
        long id;
        try {
            id = Long.parseLong(noticeId);
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        // 빈 답변 객체는 진행 가능 여부를 확인하는 요청에 사용한다.
        if (id < 1 || request.answers() == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        // JudgmentService가 공고 자격을 계산하면 결과를 공통 응답의 data에 넣는다.
        return ResponseUtil.success(SuccessCode.FINAL_JUDGMENT_EVALUATED,
                judgmentService.judgeNotice(principal.userId(), id, request.answers()));
    }
}
