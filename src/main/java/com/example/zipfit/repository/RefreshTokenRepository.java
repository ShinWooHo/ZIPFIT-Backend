package com.example.zipfit.repository;

import com.example.zipfit.domain.RefreshToken;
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

    /**
     * 한 회원의 토큰을 모두 지우기 (비밀번호 변경 때 모든 기기 로그아웃). 메서드 이름만으로 스프링이 DELETE를 만들어 줌
     */
    void deleteByUserId(Long userId);
}
