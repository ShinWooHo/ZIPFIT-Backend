package com.example.zipfit.controller;

import com.example.zipfit.client.ClaudeJudgmentClient;
import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.dto.judgment.FinalJudgmentRequest;
import com.example.zipfit.dto.judgment.FinalJudgmentResponse;
import com.example.zipfit.dto.judgment.JudgmentExplanationResponse;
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

// 전체 공고 판정, 공고별 최종 판정, 판정 근거 설명 요청을 받는다.
@RestController
// 판정 서비스를 생성자 주입으로 받는다.
@RequiredArgsConstructor
public class JudgmentController {
    // 조회와 판정은 서비스에 맡긴다.
    private final JudgmentService judgmentService;
    private final ClaudeJudgmentClient claude;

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
        long id = validateRequest(noticeId, request);
        return ResponseUtil.success(SuccessCode.FINAL_JUDGMENT_EVALUATED,
                judgmentService.judgeNotice(principal.userId(), id, request.answers()));
    }

    // 17번은 16번과 같은 answers를 받아 해당 공고의 최종 판정과 조건별 비교 근거를 다시 계산한다.
    @PostMapping("/notices/{noticeId}/judgment/explanation")
    public ResponseEntity<ApiResponse<JudgmentExplanationResponse>> explain(
            @AuthenticationPrincipal JwtPrincipal principal,
            @PathVariable("noticeId") String noticeId,
            @RequestBody FinalJudgmentRequest request
    ) {
        long id = validateRequest(noticeId, request);
        // 판정에 사용할 회원은 JWT에서 확인한다. 요청에는 공고별 추가 답변만 담는다.
        var evidence = judgmentService.collectEvidence(principal.userId(), id, request.answers());
        var judgment = evidence.judgment();
        // 조회 트랜잭션이 끝난 뒤 Claude로 설명 문장만 생성한다. 상태와 확인 필요 사유는 규칙 엔진 결과다.
        return ResponseUtil.success(SuccessCode.JUDGMENT_EXPLAINED,
                new JudgmentExplanationResponse(id, judgment.status(), judgment.reviewReason(), claude.explain(evidence)));
    }

    private static long validateRequest(String noticeId, FinalJudgmentRequest request) {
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
        return id;
    }
}
