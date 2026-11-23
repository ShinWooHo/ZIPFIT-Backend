package com.example.zipfit.repository;

import com.example.zipfit.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * 회원(users 표) DB 접근
 * JpaRepository<User, Long>: User 엔티티, PK(id) 타입은 Long
 * save(), findById(), findAll(), delete() 등 기본 기능은 자동으로 제공됨.
 */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    // 이메일 중복 확인
    boolean existsByEmail(String email);

    // 이메일로 회원 찾기 (로그인). 없으면 빈 Optional
    Optional<User> findByEmail(String email);

    // 동의 시각이 비어 있을 때만 갱신해 재요청이 와도 최초 동의 시각을 보존한다.
    @Transactional
    @Modifying
    @Query("UPDATE User u SET u.chatConsentAt = CURRENT_TIMESTAMP WHERE u.id = :id AND u.chatConsentAt IS NULL")
    void recordChatConsent(@Param("id") long userId);
}
