package com.example.zipfit.controller;

import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.dto.judgment.JudgmentSummary;
import com.example.zipfit.jwt.JwtPrincipal;
import com.example.zipfit.service.JudgmentService;
import com.example.zipfit.util.ResponseUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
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
}
