package com.example.zipfit.repository.auth;

import com.example.zipfit.entity.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

/**
 * 리프레시 토큰 DB 접근
 */
@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    // 해시로 토큰 찾기 (재발급·로그아웃 때 사용)
    Optional<RefreshToken> findByTokenHash(String tokenHash);
}
