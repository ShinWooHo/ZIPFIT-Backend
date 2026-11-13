package com.example.zipfit.error.exception;

import com.example.zipfit.error.ErrorCode;
import lombok.Getter;

/**
 * 우리가 던지는 예외 (규칙 위반, 중복 등 예상 가능한 실패)
 * ErrorCode를 하나 골라서 던지면, GlobalExceptionHandler가 받아서
 * 상태 코드와 JSON 응답으로 바꿔줌
 */
@Getter
public class BusinessException extends RuntimeException {

    // 어떤 오류인지 (상태 코드·문구를 여기서 꺼냄)
    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        // 부모에게 문구를 넘겨 로그를 같이 찍히게 함
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }
}
