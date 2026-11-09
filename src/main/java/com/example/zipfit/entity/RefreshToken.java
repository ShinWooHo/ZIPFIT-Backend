package com.example.zipfit.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

/**
 * 리프레시 토큰 (refresh_token 표)
 * 토큰 원문은 저장하지 않고 SHA-256 해시(64글자)만 저장
 * DB가 유출돼도 해시로는 로그인할 수 없음
 * 로그아웃하면 이 줄을 지움. 탈퇴하면 DB의 ON DELETE CASCADE로 같이 지워짐
 */
@Entity
@Table(name = "refresh_token")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefreshToken {

    /**
     * 토큰 번호.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "token_id")
    private Long id;

    /**
     * 회원 번호
     */
    @Column(name = "user_id", nullable = false)
    private Long userId;

    /**
     * 토큰 원문의 SHA-256 해시 (16진수 64글자). UNIQUE라 이 값으로 바로 찾음
     */
    @Column(name = "token_hash", length = 64, nullable = false, unique = true)
    private String tokenHash;

    /**
     * 만료 일시. 이 시각이 지나면 재발급에 못 씀
     */
    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    /**
     * 발급 일시
     */
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /**
     * 새 리프레시 토큰 만들기 (RefreshTokenService에서만 사용)
     */
    public static RefreshToken create(Long userId, String tokenHash, LocalDateTime expiresAt) {
        RefreshToken token = new RefreshToken();
        token.userId = userId;
        token.tokenHash = tokenHash;
        token.expiresAt = expiresAt;
        token.createdAt = LocalDateTime.now();
        return token;
    }

    /**
     * 만료됐는지
     */
    public boolean isExpired() {
        return expiresAt.isBefore(LocalDateTime.now());
    }
}
