package com.example.zipfit.controller;

import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.input.FindAllBasicInputFieldResponseDto;
import com.example.zipfit.service.InputFieldService;
import com.example.zipfit.util.ResponseUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * API 명세 11번의 GET /input-fields 요청을 받는다.
 * 추가 정보 등록 화면을 구성할 항목명, 입력 형식, 선택지를 반환한다.
 * 회원별 입력값은 별도의 프로필 API에서 다룬다.
 */
@RestController
@RequiredArgsConstructor
public class InputFieldController {
    private final InputFieldService inputFieldService;

    // 조회 대상이 고정되어 있으므로 요청 본문이나 쿼리 파라미터가 필요 없다.
    // 서비스가 조회와 검증을 끝내면 공통 성공 응답의 data에 항목 목록을 넣는다.
    // 서비스가 던진 예외는 GlobalExceptionHandler에서 오류 응답으로 변환한다.
    @GetMapping("/input-fields")
    public ResponseEntity<ApiResponse<List<FindAllBasicInputFieldResponseDto>>> getBasicInputFields() {
        return ResponseUtil.success(
                SuccessCode.BASIC_INPUT_FIELDS_FETCHED,
                inputFieldService.getBasicInputFields()
        );
    }
}
