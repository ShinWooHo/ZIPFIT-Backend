package com.example.zipfit.dto.user;

import com.example.zipfit.constant.MaritalStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import com.example.zipfit.validation.MinDate;

/**
 * 내 계정 정보 수정 요청 (PUT /users/me)
 * 이메일은 로그인 아이디라 받지 않음 (바꿀 수 없음)
 * 칸 하나씩 보는 검사만 여기서 하고, '기혼이면 혼인일 필수'처럼 두 칸을 같이 보는 검사는 UserService에서 (회원가입과 같은 방식)
 */
public record UpdateMyAccountRequestDto(
        /**
         * 이름(선택) 비우면 null로 저장
         */
        @Size(max = 20, message = "이름은 20자 이하로 입력해 주세요.")
        String name,

        /**
         * 혼인 여부(필수) SINGLE / ENGAGED / MARRIED
         */
        @NotNull(message = "혼인 여부를 선택해주세요.")
        MaritalStatus maritalStatus,

        /**
         * 혼인일. MARRIED일 때만 보냄. 형식 "2026-11-07"
         */
        @PastOrPresent(message = "혼인일은 미래 날짜일 수 없습니다.")
        @MinDate(message = "혼인일을 다시 확인해 주세요.")
        LocalDate marriageDate
) {
}
