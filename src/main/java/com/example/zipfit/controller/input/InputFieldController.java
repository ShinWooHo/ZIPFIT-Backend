package com.example.zipfit.controller.input;

import com.example.zipfit.common.response.ApiResponse;
import com.example.zipfit.common.response.SuccessCode;
import com.example.zipfit.dto.input.response.BasicInputFieldResponse;
import com.example.zipfit.service.input.InputFieldService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * input-fields 요청을 받는다.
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
// GET /input-fields 요청이 들어오면 이 메서드를 실행
    @GetMapping("/input-fields")
<<<<<<< HEAD:src/main/java/com/example/zipfit/controller/input/InputFieldController.java
    public ApiResponse<List<BasicInputFieldResponse>> getBasicInputFields() {
        return ApiResponse.success(
=======
// 기본 입력 항목 목록을 조회하고 HTTP 응답으로 반환하는 메서드
    public ResponseEntity<ApiResponse<List<FindAllBasicInputFieldResponseDto>>> getBasicInputFields() {
        // 조회 결과를 공통 API 응답 형식으로 감싸서 반환
        return ResponseUtil.success(
                // API 요청이 성공했을 때 사용할 성공 코드와 메시지
>>>>>>> 430c96c (feat: 기본 입력 항목 조회 직업 및 무주택여부 필드 수정):src/main/java/com/example/zipfit/controller/InputFieldController.java
                SuccessCode.BASIC_INPUT_FIELDS_FETCHED,
                // Service를 호출하여 DB에서 기본 입력 항목 8개를 조회
                inputFieldService.getBasicInputFields()
        );
    }
}
