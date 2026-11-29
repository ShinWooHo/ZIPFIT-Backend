package com.example.zipfit.dto.notice;

import java.math.BigDecimal;

/**
 * 공고 자격 조건 한 줄 (GET /notices/{noticeId}/rules 의 rules 원소).
 * eligibility_rule 표의 한 줄에 조건 이름(label)과 단위(unit)를 붙인 모양
 */
public record NoticeRuleResponseDto(
        Long ruleId,            // 조건 번호
        String segment,         // 대상 계층 (예: 청년, 신혼부부). null이면 모든 계층 공통
        Integer rankNo,         // 순위. null이면 순위와 상관없음
        String fieldCode,       // 조건 코드 (예: MONTHLY_INCOME_MAX)
        String label,           // 화면 표시 이름 (예: 본인 월소득 상한)
        Integer householdSize,  // 가구원 수. 소득 줄에서 가구원 수별로 나뉠 때만 값이 있음
        Integer childTier,      // 자녀 수 구간 (0명, 1명, 2 = 2명 이상). 자녀 수로 나뉠 때만 값이 있음
        String valueState,      // 값 상태: VALUE(값 있음), NONE(요건 없음), NOT_STATED(문구 없음), NEEDS_REVIEW(확인 필요)
        BigDecimal valueNum,    // 숫자 값. 단위는 unit
        String unit,            // valueNum의 단위 (원, %, 세, 명, 개월). 숫자가 없거나 단위를 모르면 null
        String valueText,       // 문장 값 (예: 120%, TRUE, 혼인기간 10년 이내)
        String incomeBasis,     // 소득 기준 종류 (예: 도시근로자 가구원수별 가구당 월평균소득)
        String addonKind,       // 가산 구분. 맞벌이 기준 줄이면 DUAL_INCOME
        String quote,           // 공고문 원문 근거 문구
        Integer quotePage,      // 근거 문구가 있는 쪽
        boolean verified        // 근거 문구(소득 줄은 금액)가 공고문에 실제로 있는지 검사를 통과했는가
) {
    // 숫자 값의 단위. DB에는 단위 칸이 없어 조건 코드로 정한다 (금액은 저장할 때 원으로 통일함)
    public static String unitOf(String fieldCode, String valueState, BigDecimal valueNum) {
        if (fieldCode == null || valueNum == null) return null;
        if (fieldCode.equals("MONTHLY_INCOME_MAX")) {
            // 금액으로 계산된 줄만 원. 계산하지 못한 줄(확인 필요 등)은 기준 %가 들어 있다
            return "VALUE".equals(valueState) ? "원" : "%";
        }
        if (fieldCode.startsWith("TOTAL_ASSETS_") || fieldCode.startsWith("CAR_VALUE_")) return "원";
        if (fieldCode.startsWith("AGE_")) return "세";
        if (fieldCode.startsWith("HOUSEHOLD_SIZE_")) return "명";
        if (fieldCode.equals("MARRIAGE_DURATION_MONTHS_MAX")) return "개월";
        if (fieldCode.startsWith("MINOR_CHILD_COUNT_")) return "명";
        if (fieldCode.equals("SUBSCRIPTION_PAYMENT_COUNT_MIN")) return "회";
        return null; // OTHER 등은 숫자의 뜻이 줄마다 달라 단위를 붙이지 않음
    }
}
