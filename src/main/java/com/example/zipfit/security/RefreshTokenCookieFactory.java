package com.example.zipfit.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * 리프레시 토큰 쿠키 만들기
 * HttpOnly: 자바스크립트(document.cookie)로 못 읽음 -> 화면에 악성 스크립트가 끼어도 못 훔쳐감
 * Secure: HTTPS에서만 보냄. 개발(http://localhost)에서는 application-dev.yaml에서 끔
 * SameSite=Lax: 다른 사이트에서 몰래 보내는 POST 요청에는 쿠키가 안 붙음 (CSRF 방어)
 * Path=/auth: /auth/refresh, /auth/logout 요청에만 쿠키가 붙음. 다른 API에는 안보냄
 */
@Component
public class RefreshTokenCookieFactory {

    public static final String COOKIE_NAME = "refresh_token";
    private static final String COOKIE_PATH = "/auth";

    private final boolean secure;
    private final JwtProperties jwtProperties;

    public RefreshTokenCookieFactory(@Value("${jwt.cookie-secure:true}") boolean secure, JwtProperties jwtProperties) {
        this.secure = secure;
        this.jwtProperties = jwtProperties;
    }

    /**
     * 로그인·재발급 시 토큰을 담은 쿠키(리프레시 토큰 유효 시간만큼 유지)
     */
    public ResponseCookie create(String rawToken) {
        return base(rawToken)
                .maxAge(jwtProperties.refreshTokenValidity())
                .build();
    }

    /**
     * 로그아웃 시 같은 이름의 빈 쿠키를 maxAge 0으로 보내서 브라우저에서 지움
     */
    public ResponseCookie delete() {
        return base("")
                .maxAge(0)
                .build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(COOKIE_NAME, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .path(COOKIE_PATH);
    }
}
