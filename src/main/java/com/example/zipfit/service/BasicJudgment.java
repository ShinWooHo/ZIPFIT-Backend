package com.example.zipfit.service;

import com.example.zipfit.constant.HousingAnswer;
import com.example.zipfit.constant.JudgmentStatus;
import com.example.zipfit.constant.MaritalStatus;
import com.example.zipfit.constant.NoticeExtractStatus;
import com.example.zipfit.constant.Occupation;
import com.example.zipfit.domain.User;
import com.example.zipfit.domain.UserProfile;
import com.example.zipfit.repository.JudgmentRepository.NoticeSnapshot;
import com.example.zipfit.repository.JudgmentRepository.Rule;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.function.Function;

import static com.example.zipfit.constant.JudgmentStatus.*;

// 공고 조건과 기본 정보만으로 신청 가능, 확인 필요, 신청 불가 중 하나를 계산한다.
final class BasicJudgment {
    // 정적 판정 메서드만 제공하므로 인스턴스 생성을 막는다.
    private BasicJudgment() {
    }

    // 공통 조건과 대상 계층별 조건을 평가하여 공고의 기본 판정 상태를 반환한다.
    static JudgmentStatus evaluate(NoticeSnapshot notice, List<Rule> rules, UserProfile profile, User user) {
        // 15번은 기존 기본정보 비교만 사용한다.
        return evaluate(notice, rules, rule -> evaluateRule(notice, rule, profile, user));
    }

    // 16번은 답변 비교를 연결하고 공통 조건 및 계층별 결과 합산은 그대로 사용한다.
    static JudgmentStatus evaluate(NoticeSnapshot notice, List<Rule> rules, Function<Rule, JudgmentStatus> ruleEvaluator) {
        // 조건 추출이 승인되지 않았거나 규칙이 없으면 판정할 근거가 부족하다.
        if (notice.extractStatus() != NoticeExtractStatus.APPROVED || rules.isEmpty()) {
            return NEEDS_REVIEW;
        }

        // 모든 대상 계층에 적용되는 공통 조건의 결과를 모은다.
        var common = new ArrayList<JudgmentStatus>();
        // 계층 코드별로 해당 계층의 조건 결과를 모은다.
        var segments = new HashMap<String, List<JudgmentStatus>>();
        // 조건을 하나씩 평가하고 적용되는 범위에 결과를 넣는다.
        for (Rule rule : rules) {
            // 15번이면 기본정보에서, 16번이면 기본정보 또는 제출 답변에서 비교할 값을 얻는다.
            JudgmentStatus status = ruleEvaluator.apply(rule);
            // 계층 코드가 비어 있으면 공통 조건이다.
            if (rule.segment() == null || rule.segment().isBlank()) {
                common.add(status);
            } else {
                // 해당 계층의 결과 목록이 없으면 생성한 뒤 이번 결과를 추가한다.
                segments.computeIfAbsent(rule.segment(), key -> new ArrayList<>()).add(status);
            }
        }

        // 모든 공통 조건을 만족하는지 확인한다.
        JudgmentStatus commonStatus = allOf(common);
        // 대상 계층이 따로 없으면 공통 조건 결과가 공고 결과다.
        if (segments.isEmpty()) {
            return commonStatus;
        }
        // 각 계층에 속한 조건을 모두 충족하는지 계산한다.
        var alternatives = segments.values().stream().map(BasicJudgment::allOf).toList();
        // 한 계층이라도 충족하면 가능, 가능한 계층은 없지만 미확정 계층이 있으면 확인 필요다.
        JudgmentStatus segmentStatus = alternatives.contains(ELIGIBLE) ? ELIGIBLE
                : alternatives.contains(NEEDS_REVIEW) ? NEEDS_REVIEW : INELIGIBLE;
        // 공통 조건과 대상 계층 판정을 함께 적용해 최종 기본 상태를 정한다.
        return allOf(List.of(commonStatus, segmentStatus));
    }

    // 모두 충족해야 하는 조건들을 하나의 상태로 합친다.
    private static JudgmentStatus allOf(List<JudgmentStatus> statuses) {
        // 필수 조건 하나가 불충족이면 다른 조건의 확인 여부와 관계없이 신청 불가다.
        if (statuses.contains(INELIGIBLE)) {
            return INELIGIBLE;
        }
        // 불충족이 없고 확인이 필요한 조건이 하나라도 있으면 확인 필요를 반환한다.
        return statuses.contains(NEEDS_REVIEW) ? NEEDS_REVIEW : ELIGIBLE;
    }

    // 규칙 한 건에 맞는 회원 입력을 골라 비교한다.
    static JudgmentStatus evaluateRule(NoticeSnapshot notice, Rule rule, UserProfile profile, User user) {
        // 검증 여부와 값 형식을 확인한다. 순위, 가산, 소득 기준표, 가구원 수별 규칙은 기본 비교 범위 밖이다.
        if (!isComparable(rule)) {
            return NEEDS_REVIEW;
        }

        // 회원가입에서 받은 값은 프로필 등록 여부와 관계없이 비교한다.
        if ("MARITAL_STATUS_EQ".equals(rule.fieldCode())) {
            // 가입 시 저장한 회원 상태를 공고의 value_text와 비교한다. 유효한 값은 SINGLE, ENGAGED, MARRIED다.
            return equalCode(user.getMaritalStatus(), rule.text(), MaritalStatus.values());
        }
        if ("MARRIAGE_DURATION_MONTHS_MAX".equals(rule.fieldCode())) {
            // 혼인 기간 비교에 필요한 공고일과 회원 정보를 전달한다.
            return compareMarriageDuration(rule, notice.noticeDate(), user);
        }

        // 프로필이 없거나 조건과 입력을 연결할 코드가 없으면 비교할 수 없다.
        if (profile == null || rule.inputCode() == null) {
            return NEEDS_REVIEW;
        }
        // 규칙 코드별로 비교에 사용할 기본 입력과 방법을 고른다.
        return switch (rule.fieldCode()) {
            // 모집공고일 기준 만 나이를 계산한다. 날짜가 없거나 생년월일이 공고일 이후면 미확정으로 전달한다.
            case "AGE_MIN", "AGE_MAX" -> compareNumber(rule, "BIRTH_DATE",
                    notice.noticeDate() == null || profile.getBirthDate() == null
                            || profile.getBirthDate().isAfter(notice.noticeDate()) ? null
                            : Period.between(profile.getBirthDate(), notice.noticeDate()).getYears());
            // 가구원 수가 규칙의 하한 이상 또는 상한 이하인지 확인한다.
            case "HOUSEHOLD_SIZE_MIN", "HOUSEHOLD_SIZE_MAX" ->
                    compareNumber(rule, "HOUSEHOLD_SIZE", profile.getHouseholdSize());
            // 만원 단위의 본인 월소득을 상한과 비교한다.
            case "MONTHLY_INCOME_MAX" -> compareNumber(rule, "MONTHLY_INCOME", profile.getMonthlyIncome());
            // 본인 명의 총자산을 상한과 비교한다.
            case "TOTAL_ASSETS_SELF_MAX" -> compareNumber(rule, "TOTAL_ASSETS", profile.getTotalAssetsSelf());
            // 세대 합산 총자산을 상한과 비교한다.
            case "TOTAL_ASSETS_HOUSEHOLD_MAX" -> compareNumber(rule, "TOTAL_ASSETS", profile.getTotalAssetsHousehold());
            // 본인 명의 자동차 가액을 상한과 비교한다.
            case "CAR_VALUE_SELF_MAX" -> compareNumber(rule, "CAR_VALUE", profile.getCarValueSelf());
            // 세대 합산 자동차 가액을 상한과 비교한다.
            case "CAR_VALUE_HOUSEHOLD_MAX" -> compareNumber(rule, "CAR_VALUE", profile.getCarValueHousehold());
            // 회원 본인의 무주택 응답을 비교한다.
            case "HOMELESS_SELF_EQ" -> compareHousing(rule, "HOMELESS_SELF", profile.getHomelessSelf());
            // 가구원 전체의 무주택 응답을 비교한다.
            case "HOMELESS_HOUSEHOLD_EQ" -> compareHousing(rule, "HOMELESS_HOUSEHOLD", profile.getHomelessHousehold());
            // 회원이 복수 선택한 학업·직업 상태에 요구 코드가 있는지 확인한다.
            case "OCCUPATION_GROUP_EQ" -> compareOccupation(rule, profile);
            // 추가 입력이 필요한 규칙과 해석할 수 없는 규칙은 확인 필요로 처리한다.
            default -> NEEDS_REVIEW;
        };
    }

    // 추가 답변에도 기본 판정과 같은 검증 상태와 단일 기준값 정책을 적용한다.
    static boolean isComparable(Rule rule) {
        return rule.verified() && "VALUE".equals(rule.valueState()) && rule.fieldCode() != null
                && rule.rank() == null && rule.addonKind() == null && rule.childTier() == null
                && rule.incomeBasis() == null && rule.householdSize() == null;
    }

    private static JudgmentStatus compareMarriageDuration(Rule rule, LocalDate noticeDate, User user) {
        // 공고 규칙의 value_num은 허용되는 최대 혼인 개월 수다. 예를 들어 7년은 84개월이다.
        BigDecimal months = rule.amount();
        // 기준값은 0 이상의 정수 개월이어야 하며, 정수 범위에 들어야 한다.
        if (months == null || months.signum() < 0 || months.stripTrailingZeros().scale() > 0
                || months.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0
                // 회원의 혼인 상태가 확인되어야 기간 조건을 평가할 수 있다.
                || user.getMaritalStatus() == null) {
            return NEEDS_REVIEW;
        }
        // 혼인 기간 조건은 기혼자에게 적용한다. 미혼과 예비신혼은 이 조건을 충족하지 못한다.
        if (user.getMaritalStatus() != MaritalStatus.MARRIED) {
            return INELIGIBLE;
        }
        // 기혼자의 회원가입 정보에서 혼인일을 꺼낸다.
        LocalDate marriageDate = user.getMarriageDate();
        // 비교할 두 날짜 중 하나가 없으면 신청 가능 여부를 확정할 수 없다.
        if (noticeDate == null || marriageDate == null) {
            return NEEDS_REVIEW;
        }
        // 모집공고일 이후 혼인했다면 모집공고일 기준으로 조건을 충족하지 못한다.
        if (marriageDate.isAfter(noticeDate)) {
            return INELIGIBLE;
        }

        // 혼인일에 기준 개월을 더한다. 공고일이 그 날짜까지면 충족하고 하루라도 지나면 불충족이다.
        return noticeDate.isAfter(marriageDate.plusMonths(months.intValueExact())) ? INELIGIBLE : ELIGIBLE;
    }

    // 나이, 가구원 수, 금액을 숫자 경계값과 비교한다.
    private static JudgmentStatus compareNumber(Rule rule, String inputCode, Number input) {
        // 입력 매핑이 다르거나 값이 없거나 기준값이 음수면 안전하게 확인 필요로 처리한다.
        if (!inputCode.equals(rule.inputCode()) || input == null || rule.amount() == null
                || rule.amount().signum() < 0) {
            return NEEDS_REVIEW;
        }
        // DB 기준값의 소수점을 유지해 실제 입력과 비교한다.
        int comparison = BigDecimal.valueOf(input.longValue()).compareTo(rule.amount());
        // MIN은 기준 이상, MAX는 기준 이하를 허용하므로 경계값도 충족한다.
        boolean matches = rule.fieldCode().endsWith("_MIN") ? comparison >= 0 : comparison <= 0;
        // 경계값을 충족했는지 규칙 결과로 반환한다.
        return matches ? ELIGIBLE : INELIGIBLE;
    }

    // 무주택 응답은 예·아니오가 확정된 경우에만 비교한다.
    private static JudgmentStatus compareHousing(Rule rule, String inputCode, HousingAnswer input) {
        // 입력 매핑 오류나 회원·규칙의 '모름' 상태는 확인이 필요하다.
        if (!inputCode.equals(rule.inputCode()) || input == HousingAnswer.UNKNOWN
                || HousingAnswer.UNKNOWN.name().equals(rule.text())) {
            return NEEDS_REVIEW;
        }
        // 유효한 무주택 코드인지 검증하고 회원 응답과 일치하는지 판단한다.
        return equalCode(input, rule.text(), HousingAnswer.values());
    }

    // 복수 선택한 학업·직업 상태를 처리한다.
    private static JudgmentStatus compareOccupation(Rule rule, UserProfile profile) {
        // 회원이 선택한 학업·직업 상태 목록을 가져온다.
        var occupations = profile.getOccupationGroups();
        // 입력 매핑 또는 선택값이 없으면 확인 필요로 처리한다.
        if (!"OCCUPATION_GROUPS".equals(rule.inputCode()) || occupations == null || occupations.isEmpty()) {
            return NEEDS_REVIEW;
        }
        // 정의된 코드만 비교 대상으로 인정한다.
        for (var occupation : Occupation.values()) {
            // 조건의 코드가 유효하면 회원의 선택 목록에서 찾는다.
            if (occupation.name().equals(rule.text())) {
                return occupations.contains(occupation) ? ELIGIBLE : INELIGIBLE;
            }
        }
        // 어느 코드와도 일치하지 않는 기준은 확인이 필요하다.
        return NEEDS_REVIEW;
    }

    // 단일 선택 조건이 정의된 코드인지 검사하고 회원 응답과 비교한다.
    private static JudgmentStatus equalCode(Enum<?> actual, String expected, Enum<?>[] codes) {
        // 회원이 값을 제공하지 않았다면 확인 필요다.
        if (actual == null) {
            return NEEDS_REVIEW;
        }
        // DB에 저장된 기준을 정의된 코드 목록에서 찾는다.
        for (var code : codes) {
            // 기준이 유효하면 같은 enum 값인지 비교한다.
            if (code.name().equals(expected)) {
                return actual == code ? ELIGIBLE : INELIGIBLE;
            }
        }
        return NEEDS_REVIEW;
    }
}
