package com.example.zipfit.util;

import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.ApiResponse;
import org.springframework.http.ResponseEntity;

/**
 * 성공 응답을 만드는 도구
 * 컨틀롤러는 return ResponseUtil.success(성공코드, 데이터); 한 줄로 응답
 * 모든 API가 이 도구를 써서 응답 모양 { success, status, code, message, data }가 하나로 유지됨
 * (쿠키처럼 헤더를 붙여야 하는 로그인·재발급·로그아웃은 컨트롤러에서 직접 만듦)
 */
public class ResponseUtil {

    // 도구 모음이라 객체를 만들지 못하게 막음
    private ResponseUtil() {
    }

    /**
     * 성공 + 데이터 있음 (예: 회원가입 -> 회원번호)
     */
    public static <T>ResponseEntity<ApiResponse<T>> success(SuccessCode successCode, T data) {
        return ResponseEntity.status(successCode.getStatus()).body(ApiResponse.success(successCode, data));
    }

    /**
     * 성공 + 데이터 없음 (예: 이메일 사용 가능)
     */
    public static ResponseEntity<ApiResponse<Void>> success(SuccessCode successCode) {
        return success(successCode, null);
    }
}
