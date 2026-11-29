package com.example.zipfit.domain;

import com.example.zipfit.constant.MaritalStatus;
import com.example.zipfit.constant.Role;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 회원 (users 표)
 * - 회원가입 때 받는 정보만 담음.
 * - 판정용 정보(생년월일, 소득, 자산 등)는 UserProfile(user_profile 표)에 따로 있음.
 */
@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA용 빈 생성자.
public class User {

    /** 회원 번호. DB의 AUTO_INCREMENT가 저장할 때 자동으로 붙음. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_id")
    private Long id;

    /** 이메일 (로그인 아이디). DB에 UNIQUE가 걸려 있어 중복 가입이 안 됨. */
    @Column(name = "email", length = 100, unique = true)
    private String email;

    /** 비밀번호. 원문이 아니라 BCrypt로 암호화한 값을 저장. */
    @Column(name = "password_hash", length = 255)
    private String passwordHash;

    /** 이름 */
    @Column(name = "name", length = 50)
    private String name;

    /** 혼인 여부 (필수). DB에는 "SINGLE"처럼 글자로 저장. */
    @Enumerated(EnumType.STRING)
    @Column(name = "marital_status", length = 20, nullable = false)
    private MaritalStatus maritalStatus;

    /** 혼인일. 기혼(MARRIED)일 때만 값이 있음. */
    @Column(name = "marriage_date")
    private LocalDate marriageDate;

    /** 회원 구분 (필수). 가입하면 항상 USER. */
    @Enumerated(EnumType.STRING)
    @Column(name = "role", length = 10, nullable = false)
    private Role role;

    /** 개인정보 수집·이용에 동의한 시각 */
    @Column(name = "privacy_consent_at")
    private LocalDateTime privacyConsentAt;

    /**
     * 챗봇 이용 동의 시각
     * 챗봇 이용에 동의한 시각 NULL이면 아직 동의 안 함(가입 때가 아니라 챗봇 처음 사용 시 받음)
     */
    @Column(name = "chat_consent_at")
    private LocalDateTime chatConsentAt;

    /** 가입 일시. 저장 직전에 자동으로 채움. (onCreate 참고) */
    @Column(name = "created_at")
    private LocalDateTime createdAt;

    /**
     * 회원 만들기. User.builder()...build() 로만 만듦.
     * role은 일부러 받지 않음.
     */
    @Builder
    private User(String email,
                 String passwordHash,
                 String name,
                 MaritalStatus maritalStatus,
                 LocalDate marriageDate,
                 LocalDateTime privacyConsentAt) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.name = name;
        this.maritalStatus = maritalStatus;
        this.marriageDate = marriageDate;
        this.privacyConsentAt = privacyConsentAt;
        this.role = Role.USER;
    }

    /** DB에 처음 저장(INSERT)되기 직전에 JPA가 자동으로 불러옴. 가입 시각을 기록. */
    @PrePersist
    void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    /**
     * 계정 정보 수정 (my 화면). 이메일 · 권한은 못 바꿈
     * 혼인일 정리(기혼이 아니면 null)는 UserService에서 해서 넘겨줌
     */
    public void updateAccount(String name, MaritalStatus maritalStatus, LocalDate marriageDate) {
        this.name = name;
        this.maritalStatus = maritalStatus;
        this.marriageDate = marriageDate;
    }

    /**
     * 비밀번호 변경. 원문이 아니라 BCrypt로 암호화된 값을 받음
     */
    public void changePassword(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
    }

    /**
     * 챗봇 동의 관련 메소드
     * 챗봇 이용 동의. 동의한 시각을 기록하고, 철회 전까지 계속 유지
     */
    public void agreeChat() {
        this.chatConsentAt = LocalDateTime.now();
    }

    /**
     * 챗봇 이용 동의 철회 (my -> 동의 관리) 다음에 챗봇에 들어오면 다시 물어봄
     */
    public void withdrawChat() {
        this.chatConsentAt = null;
    }

    /**
     * 챗봇을 쓸 수 있는지 (동의했는지)
     */
    public boolean hasChatConsent() {
        return chatConsentAt != null;
    }
}
