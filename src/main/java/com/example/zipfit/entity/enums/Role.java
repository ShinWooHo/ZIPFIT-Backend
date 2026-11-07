package com.example.zipfit.entity.enums;

/**
 * 회원 구분 (users.role)
 * - DB에는 이름 그대로 글자로 저장. (DB 기본값: 'USER')
 * - 회원가입하면 항상 USER예요.
 * - Spring Security에서 관리자 API(ADMIN 전용)를 막을 때 사용.
 */
public enum Role {
    USER,   // 일반 회원
    ADMIN   // 관리자 (공고 검수 등)
}
