package com.example.zipfit.dto;

import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.FieldErrorDetail;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/**
 * 모든 API 응답의 공통 틀 (본문 JSON)
 * HTTP 상태 코드는 ResponseEntity로 따로 정함. 여기는 본문만
 * 성공: { success:true, status, code, message, data }
 * 실패: { success:false, status, code, message, errors(입력값 오류일 때만) }
 * null인 칸은 JSON에서 빠짐 (@JsonInclude)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean success,                    // 성공 여부
        int status,
        String code,                        // 성공·실패 코드 이름 (SuccessCode/ErrorCode의 name, 예: "SIGNUP_SUCCESS")
        String message,                     // 화면에 보여줄 메시지
        T data,                             // 성공 시 결과 데이터
        List<FieldErrorDetail> errors) {    // 입력값 검사 실패 시 칸별 오류 목록

    // 성공
    public static <T> ApiResponse<T> success(SuccessCode successCode, T data) {
        return new ApiResponse<>(true, successCode.getStatus().value(), successCode.name(), successCode.getMessage(), data, null);
    }

    // 실패
    public static <T> ApiResponse<T> fail(ErrorCode errorCode) {
        return new ApiResponse<>(false, errorCode.getStatus().value(), errorCode.name(), errorCode.getMessage(), null, null);
    }

    // 실패 + 칸별 오류 (입력값 검사 실패)
    public static <T> ApiResponse<T> fail(ErrorCode errorCode, List<FieldErrorDetail> errors) {
        return new ApiResponse<>(false, errorCode.getStatus().value(), errorCode.name(), errorCode.getMessage(), null, errors);
    }
}
