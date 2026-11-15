package com.example.zipfit.entity.enums;

/**
 * 회원에게 해당하는 학업·직업 상태를 정의한다.
 * DB의 OCCUPATION_GROUPS 선택지에는 이 enum의 이름을 코드로 사용한다.
 * 예를 들어 대학생이면서 취업을 준비하는 회원은 STUDENT와 JOB_SEEKER를 함께 선택할 수 있다.
 * 세 상태에 모두 해당하지 않는 회원은 NONE만 선택한다.
 */
public enum Occupation {
    // 대학생: 현재 대학에 재학 중인 상태
    STUDENT,
    // 취업준비생: 취업을 준비하고 있는 상태
    JOB_SEEKER,
    // 사회초년생: 취업 후 경력이 짧은 상태
    EARLY_CAREER,
    // 해당 없음: 위 세 상태에 모두 해당하지 않을 때 단독으로 선택한다.
    NONE
}
