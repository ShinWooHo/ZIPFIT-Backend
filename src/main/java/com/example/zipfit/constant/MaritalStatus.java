package com.example.zipfit.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 혼인 여부 (users.marital_status)
 *
 * - DB에는 이름 그대로 글자로 저장. (예: "SINGLE")
 * - 신혼부부 공고의 자격 판정에 사용.
 * - 혼인일(users.marriage_date)은 MARRIED일 때만 입력받음.
 * - 공통 코드 조회(GET /common/code/MARITAL_STATUS)로 화면 이름과 함께 내려감
 */
@Getter
@RequiredArgsConstructor
public enum MaritalStatus implements CommonCode {
    SINGLE("미혼"),     // 미혼
    ENGAGED("예비 신혼부부"),    // 예비 신혼부부 (혼인 예정일은 받지 않음)
    MARRIED("기혼");     // 기혼

    private final String label;
}
