package com.example.zipfit.dto.user;

import com.example.zipfit.constant.MaritalStatus;
import com.example.zipfit.domain.User;
import java.time.LocalDate;

/**
 * 내 계정 정보 조회 응답 (GET /users/me)
 * my 화면 '계정' 구역에 보여 줄 가입 정보만 담음. 비밀번호(해시) · 권한 · 동의 시각은 보내지 않음
 * name: 가입 때 비워두면 null
 * maritalStatus: SINGLE / ENGAGED / MARRIED
 * marriageDate: 기혼(MARRIED)일 때만 값이 있음. 형식 "2026-11-07"
 */
public record MyAccountResponseDto(
        String email,
        String name,
        MaritalStatus maritalStatus,
        LocalDate marriageDate
) {

    /**
     * 회원에서 화면에 필요한 칸만 꺼내 만들기
     */
    public static MyAccountResponseDto from(User user) {
        return new MyAccountResponseDto(
                user.getEmail(),
                user.getName(),
                user.getMaritalStatus(),
                user.getMarriageDate()
        );
    }
}
