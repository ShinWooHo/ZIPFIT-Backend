package com.example.zipfit.dto.auth.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * 로그인 요청 (POST /auth/login, API 29)
 * 형식 검사만 여기서 함. 이메일·비밀번호가 맞는지는 AuthService에서 확인
 */
public record LoginRequest(
        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "이메일 형식이 올바르지 않습니다.")
        String email,

        @NotBlank(message = "비밀번호를 입력해 주세요")
        String password
) {
}
