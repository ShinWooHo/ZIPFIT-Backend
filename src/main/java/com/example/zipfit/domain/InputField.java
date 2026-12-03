package com.example.zipfit.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * input_field 테이블에서 화면의 입력 항목 정의를 읽기 위한 JPA 엔티티.
 * 기본 입력 항목과 공고별 추가 질문에 필요한 컬럼을 매핑한다.
 */
@Entity
@Table(name = "input_field")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InputField {
    // input_code가 테이블의 기본키이며 Repository에서 사용하는 ID 타입은 String이다.
    @Id
    @Column(name = "input_code")
    private String inputCode;

    // 필드명과 DB 컬럼명이 같은 화면 표시 이름.
    private String label;

    // DATE는 날짜, NUMBER는 숫자, SELECT는 단일 선택, MULTI는 복수 선택을 뜻한다.
    @Column(name = "input_type")
    private String inputType;

    // 기본 항목 여부다. 회원가입에서 받는 혼인 정보도 기본 항목이므로 서비스에서 조회 범위를 좁힌다.
    @Column(name = "is_basic")
    private Boolean basic;

    // 추가 질문 조회 (13번) 조회에서 서비스가 사용자에게 보여줄 문구로 사용한다.
    @Column(name = "question_template")
    private String questionTemplate;

    // 선택 코드와 표시 문구를 담은 JSON 문자열이다. 서비스에서 객체 목록으로 변환한다.
    @Column(name = "choice_options")
    private String choiceOptions;

    // 숫자 입력칸의 단위다. 날짜나 선택 항목에는 단위가 없을 수 있다.
    @Column(name = "unit")
    private String unit;

    // 값을 모를 때 어디서 확인하는지 (추가 질문의 '어디서 확인하나요' 안내에 씀)
    @Column(name = "check_method")
    private String checkMethod;

    // 확인할 수 있는 사이트 주소
    @Column(name = "check_url")
    private String checkUrl;
}
