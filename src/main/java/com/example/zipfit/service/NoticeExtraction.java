package com.example.zipfit.service;

import com.example.zipfit.dto.notice.ShNoticeDetails;
import java.math.BigDecimal;
import java.util.List;

// 클로드가 공고문에서 뽑은 결과
public record NoticeExtraction(String noticeDate, List<Segment> segments, List<Rule> rules,
                               List<IncomeRule> incomeRules,
                               List<String> applyMethods, // 신청 방법: ONLINE, MOBILE, VISIT, MAIL 중 해당하는 것 전부
                               String applyMethodQuote, // 신청 방법 원문 근거
                               ShNoticeDetails shDetails
) {
    public NoticeExtraction(String noticeDate, List<Segment> segments, List<Rule> rules,
                            List<IncomeRule> incomeRules, List<String> applyMethods, String applyMethodQuote) {
        this(noticeDate, segments, rules, incomeRules, applyMethods, applyMethodQuote, null);
    }

    // 신청 방법 없이 만들 때 (신청 방법을 받기 전에 저장해 둔 답, 테스트)
    public NoticeExtraction(String noticeDate, List<Segment> segments, List<Rule> rules,
                            List<IncomeRule> incomeRules) {
        this(noticeDate, segments, rules, incomeRules, List.of(), "");
    }

    // 공고문의 입주 대상 계층 하나
    public record Segment(
            String id, // S1, S2처럼 이 답 안에서만 쓰는 번호
            String name, // 공고문 계층 이름
            String group // STUDENT, YOUTH, NEWLYWED, SINGLE_PARENT, ELDERLY, RECIPIENT, OTHER
    ){}

    // 자격 조건 한 줄 (소득 제외)
    public record Rule(
            String fieldCode, // 조건 종류 (AGE_MAX 이런거)
            String segment, // 대상 계층 (모델 답에서는 계층 번호, 저장 전에 이름으로 바꿈)
            Integer rankNo, // 순위
            Integer householdSize, // 가구원 수
            Integer childTier, // 자녀 수
            String incomeBasis, // 소득 기준 종류 (소득 규칙을 펼친 줄에만 들어감)
            String valueState, //  VALUE, NONE, NOT_STATED, NEEDS_REVIEW
            BigDecimal number, // 공고문에 적힌 숫자
            String  unit, // 공고문에 적힌 단위
            String  text, // 숫자가 아닌 값
            String  quote, // 원문 근거
            Integer  quotePage // 근거 쪽 수
    ){}

    // 소득 규칙 한 줄: 금액이 아니라 기준 %와 가산 %p
    public record IncomeRule(
            String segment, // 대상 계층 (Rule과 같음)
            Integer rankNo, // 순위
            String valueState, // VALUE, NONE, NOT_STATED(그 계층에 소득 기준 문구가 없음), NEEDS_REVIEW
            String incomeBasis, // 기준 이름 (도시근로자 가구원수별 가구당 월평균소득 등)
            Integer baseYear, // 기준표 연도
            BigDecimal basePercent, // 가산 없는 가구(3인 이상, 자녀 0명)의 기준 %
            BigDecimal householdGain1, // 1인 가구 가산 %p
            BigDecimal householdGain2, // 2인 가구 가산 %p
            BigDecimal childGain1, // 자녀 1명 가산 %p
            BigDecimal childGain2, // 자녀 2명 이상 가산 %p
            BigDecimal dualIncomeBasePercent, // 맞벌이 기준 % (가산 전)
            Integer fixedHouseholdSize, // 실제 가구원 수와 상관없이 이 가구원 수 기준 하나만 적용 (없으면 0)
            String note, // 계산 규칙으로 못 적은 이유 등
            String quote, // 원문 근거
            Integer quotePage // 근거 쪽 수
    ){}
}
