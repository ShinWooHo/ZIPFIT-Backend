package com.example.zipfit.service;

import java.math.BigDecimal;
import java.util.List;

// 클로드가 공고문에서 뽑은 결과
public record NoticeExtraction(String noticeDate, List<Rule> rules) {

    // 자격 조건 한 줄
    public record Rule(
            String fieldCode, // 조건 종류 (AGE_MAX 이런거)
            String segment, // 대상 계층
            Integer rankNo, // 순위
            Integer householdSize, // 가구원 수
            Integer childTier, // 자녀 수
            String incomeBasis, // 소득 기준 종류
            String valueState, //  VALUE, NONE, NOT_STATED
            BigDecimal number, // 공고문에 적힌 숫자
            String  unit, // 공고문에 적힌 단위
            String  text, // 숫자가 아닌 값
            String  quote, // 원문 근거
            Integer  quotePage // 근거 쪽 수
    ){}
}