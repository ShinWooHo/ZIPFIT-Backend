package com.example.zipfit.security;

import com.example.zipfit.entity.enums.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;
import javax.crypto.SecretKey;
import java.time.Duration;
import java.util.Date;

/**
 * 액세스 토큰(JWT)만들기·검사
 * 토큰 안에는 회원 번호(subject)와 회원 구분(Role)만 넣음. 이메일,이름 같은 개인정보는 안 넣음.
 * (JWT 내용은 암호화가 아니라 Base64라서 누구나 열어 볼 수 있음)
 * 서명은 HS256. 비밀 키로 서명해서 내용을 바꾸면 검사에서 걸림
 * 리프레시 토큰은 JWT가 아니라 무작위 문자열로 따로 만듦 (3단계)
 */
@Component
public class JwtProvider {

    private static final String ROLE_CLAIM = "role";

    private final SecretKey key;
    private final Duration accessTokenValidity;

    public JwtProvider(JwtProperties properties) {
        // Base64 글자를 원래 32바이트로 되돌려서 HMAC 키로 만듦
        // 32바이트보다 짧으면 jjwt가 WeakKeyException을 던져서 앱이 안 켜짐 (일부러 그렇게 둠)
        this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(properties.secret()));
        this.accessTokenValidity = properties.accessTokenValidity();
    }

    /**
     * 로그인 성공 시 액세스 토큰 발급
     */
    public String createAccessToken(Long userId, Role role) {
        Date now = new Date();
        Date expiresAt = new Date(now.getTime() + accessTokenValidity.toMillis());
        return Jwts.builder()
                .subject(String.valueOf(userId))        // 누구의 토큰인지 (회원 번호)
                .claim(ROLE_CLAIM, role.name())         // USER / ADMIN
                .issuedAt(now)                          // 발급 시각
                .expiration(expiresAt)                  // 만료 시각
                .signWith(key)                          // 비밀 키로 서명 (키 길이에 맞춰 HS256선택)
                .compact();
    }

    /**
     * 토큰 검사 후 안의 정보 꺼내기
     * 서명이 틀리거나, 만료됐거나, 형식이 이상하면 JwtException을 던짐
     * -> 5단계 JWT필터에서 잡아서 401로 처리
     */
    public AccessTokenInfo parseAccessToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        Long userId = Long.valueOf(claims.getSubject());
        Role role = Role.valueOf(claims.get(ROLE_CLAIM, String.class));
        return new AccessTokenInfo(userId, role);
    }

    /**
     * 토큰에서 꺼낸 정보
     */
    public record AccessTokenInfo(Long userId, Role role) {}
}
