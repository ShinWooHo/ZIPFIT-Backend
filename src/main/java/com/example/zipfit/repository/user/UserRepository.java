package com.example.zipfit.repository.user;

import com.example.zipfit.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * 회원(users 표) DB 접근
 * JpaRepository<User, Long>: User 엔티티, PK(id) 타입은 Long
 * save(), findById(), findAll(), delete() 등 기본 기능은 자동으로 제공됨.
 */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    // 이메일 중복 확인
    boolean existsByEmail(String email);
}
