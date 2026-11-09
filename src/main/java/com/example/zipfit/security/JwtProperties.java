package com.example.zipfit.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.time.Duration;

/**
 * JWT 설정값 (application.yaml의 jwt: 아래)
 * secret: Base64로 된 비밀 키. 환경변수 JWT_SECRET에서 옴
 * accessTokenValidity:  엑세스 토큰 만료 기간
 * refreshTokenValidity: 리프레시 토큰 만료 기간
 * yaml의 access-token-validity 같은 이름이 자동으로 accessTokenValidity에 들어감
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(
        String secret,
        Duration accessTokenValidity,
        Duration refreshTokenValidity
) {
}
