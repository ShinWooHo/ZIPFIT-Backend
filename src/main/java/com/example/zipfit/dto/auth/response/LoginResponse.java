package com.example.zipfit.dto.auth.response;

/**
 * 로그인 응답 본문의 data (POST /auth/login, API 29)
 * accessToken: 이후 요청마다 "Authorization: Bearer {accessToken}" 헤더로 보냄
 * expiresIn: 액세스 토큰 유혀 시간(초). 프론트가 만료 시점을 미리 알 수 있게 줌
 * 리프레시 토큰은 본문에 넣지 않고 HttpOnly 쿠키로만 보냄 (스크립트가 못 읽게)
 */
public record LoginResponse(
        String accessToken,
        long expiresIn
) {
}
