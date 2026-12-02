package com.example.zipfit.dto.auth;

import com.example.zipfit.constant.MaritalStatus;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import com.example.zipfit.validation.MinDate;

/**
 * 회원가입 요청 (POST /auth/signup, API 27)
 * 프론트 회원가입 화면에서 보내는 JSON 모양
 * 칸 하나씩 보는 검사만 여기서 함
 * 기혼이면 혼인일 "필수"처럼 두 칸을 같이 보는 검사는 UserService에서 진행
 * role , 가입 일시, 동의 시각은 받지 않음. (서버가 정함)
 */
public record SignupRequestDto(
        /** 이메일 (로그인 아이디).
         */
        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "이메일 형식이 올바르지 않습니다.")
        String email,

        /** 원문 비밀번호.
         * 비밀번호는 8~64자로 입력 받음.
         */
        @NotBlank(message = "비밀번호를 입력해 주세요.")
        @Size(min = 8, max = 64, message = "비밀번호는 8~64자로 입력해 주세요.")
        String password,

        /** 이름 (선택). 빈칸이면 Null로 저장
         * 20자 이내로 입력 받음.
         */
        @Size(max = 20, message = "이름은 20자 이하로 입력해주세요.")
        String name,

        /** 혼인 여부 (필수). SINGLE / ENGAGED / MARRIED
         */
        @NotNull(message = "혼인 여부를 선택해 주세요.")
        MaritalStatus maritalStatus,

        /** 혼인일. MARRIED일 때만 보냄.
         * 형식: "2026-11-07"
         * 미래 날짜와 1900년 이전 날짜는 받지 않음 (내 계정 수정과 같은 규칙)
         */
        @PastOrPresent(message = "혼인일은 미래 날짜일 수 없습니다.")
        @MinDate(message = "혼인일을 다시 확인해 주세요.")
        LocalDate marriageDate,

        /** [필수] 개인정보 수집·이용 동의. True일때만 가입되고, 동의시각은 서버가 기록.
         *
         */
        @AssertTrue(message = "개인정보 수집·이용에 동의해 주세요.")
        boolean privacyAgreed,

        /**
         * [선택] 새 공고 알림 받기. 체크 안 되면 false
         *
         * 안 보내도 되는 값이라 Boolean으로 받음
         * (boolean이면 값이 빠졌을 때 요청 형식 오류가 남)
         */
        Boolean notificationAgreed) {}
