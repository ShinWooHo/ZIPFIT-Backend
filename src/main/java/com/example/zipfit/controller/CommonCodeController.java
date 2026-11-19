package com.example.zipfit.controller;

import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.dto.common.CommonCodeDto;
import com.example.zipfit.service.CommonCodeService;
import com.example.zipfit.util.ResponseUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

/**
 * 공통 코드 API (로그인 없이 사용: 회원가입 화면에서도 써야 함)
 */
@RestController
@RequestMapping("/common")
@RequiredArgsConstructor
public class CommonCodeController {

    private final CommonCodeService commonCodeService;

    /**
     * 공통 코드 조회 (GET /common/code/{commTypCd}, API 42)
     * 예: GET /common/code/MARITAL_STATUS -> [{ code: "SINGLE", Label: "미혼" }, ...]
     * 없는 종류면 404 COMMON_CODE_NOT_FOUND
     */
    @GetMapping("/code/{commTypCd}")
    public ResponseEntity<ApiResponse<List<CommonCodeDto>>> getCodes(@PathVariable String commTypCd) {
        return ResponseUtil.success(SuccessCode.COMMON_CODES_FETCHED, commonCodeService.getCodes(commTypCd));
    }
}

