package com.example.zipfit.entity.enums;

/**
 * 혼인 여부 (users.marital_status)
 *
 * - DB에는 이름 그대로 글자로 저장. (예: "SINGLE")
 * - 신혼부부 공고의 자격 판정에 사용.
 * - 혼인일(users.marriage_date)은 MARRIED일 때만 입력받음.
 */
public enum MaritalStatus {
    SINGLE,     // 미혼
    ENGAGED,    // 예비 신혼부부 (혼인 예정일은 받지 않음)
    MARRIED     // 기혼
}
