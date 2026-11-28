package com.example.zipfit.service;

import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.domain.RefreshToken;
import com.example.zipfit.repository.RefreshTokenRepository;
import com.example.zipfit.jwt.JwtProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

/**
 * 리프레시 토큰 발급
 * 토큰 = 32바이트 무작위 값(JWT 아님, 안에 정보 없음)
 * 브라우저에는 원문 쿠기로 주고, DB에는 SHA-256 해시만 저장
 * 재발급·로그아웃은 6·7단계에서 추가
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final int TOKEN_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom(); // 암호용 난수

    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtProperties jwtProperties;

    /**
     * 로그인 성공 시 리프레시 토큰 발급
     * @return 토큰 원문 (쿠키에 담아 보낼 값). DB에는 원문이 남지 않음
     */
    @Transactional
    public String issue(Long userId) {
        String rawToken = generateRawToken();
        LocalDateTime expiresAt = LocalDateTime.now().plus(jwtProperties.refreshTokenValidity());
        refreshTokenRepository.save(RefreshToken.create(userId, hash(rawToken), expiresAt));

        return rawToken;
    }

    /**
     * 재발급 때 리프레시 토큰 교체 (POST /auth/refresh)
     * 1. 받은 원문을 해시로 바꿔 DB에서 찾음 -> 없으면 INVALID_REFRESH_TOKEN
     * 2. 만료됐으면 INVALID_REFRESH_TOKEN
     *      (예외가 나면 트랜잭션이 취소돼서 여기서 지워도 다시 살아남. 만료된 줄 정리는 나중에 따로)
     * 3. 쓴 토큰은 지우고 새 토큰을 발급 (한 번 쓴 리프레시 토큰은 다시 못 씀 = 토큰 교체)
     * @return 회원 번호와 새 토큰 원문
     */
    @Transactional
    public Rotation rotation(String rawToken) {
        RefreshToken saved = refreshTokenRepository.findByTokenHash(hash(rawToken))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN));

        if (saved.isExpired()) {
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }

        // 사용한 토큰 바로 버림
        refreshTokenRepository.delete(saved);
        Long userId = saved.getUserId();
        return new Rotation(userId, issue(userId));
    }

    /**
     * 로그아웃 시 리프레시 토큰 폐기 (POST /auth/logout)
     * 받은 원문을 해시로 바꿔 DB에서 찾고, 있으면 지움,
     * 없으면(이미 지워졌거나 만료 정리됨) 아무것도 안 함 -> 오류를 내지 않음
     * 그 기기의 토큰 1줄만 지움 (다른 기기 로그인은 그대로 유지)
     */
    @Transactional
    public void revoke(String rawToken) {
        refreshTokenRepository.findByTokenHash(hash(rawToken))
                .ifPresent(refreshTokenRepository::delete);
    }

    /**
     * 한 회원의 리프레시 토큰을 모두 폐기 (비밀번호 변경 때)
     * 모든 기기에서 다음 재발급이 실패해서, 새 비밀번호로 다시 로그인해야 함
     */
    @Transactional
    public void revokeAll(Long userId) {
        refreshTokenRepository.deleteByUserId(userId);
    }

    /**
     * 토큰 교체 결과 (회원 번호, 새 토큰 원문)
     */
    public record Rotation(Long userId, String newRawToken) {}

    /**
     * 32바이트 무작위 값 -> URL·쿠키에 안전한 Base64 글자 (끝의 = 없이 43글자)
     * @return
     */
    private String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * 토큰 원문 -> SHA-256 해시 (16진수 64글자). 같은 원문이면 항상 같은 값
     */
    static String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다.", e);
        }
    }
}
