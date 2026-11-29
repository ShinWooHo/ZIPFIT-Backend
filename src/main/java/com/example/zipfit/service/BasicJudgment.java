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
import com.example.zipfit.repository.JudgmentRepository.RuleDisplay;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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

        // 계층(segment)마다, 그 안에서 순위(rank)마다 결과를 모은다. 계층이 없는 줄은 공통 조건(null)이다.
        var scopes = new HashMap<String, Map<Integer, List<JudgmentStatus>>>();
        for (Rule rule : rules) {
            // 15번이면 기본정보에서, 16번이면 기본정보 또는 제출 답변에서 비교할 값을 얻는다.
            JudgmentStatus status = ruleEvaluator.apply(rule);
            String segment = rule.segment() == null || rule.segment().isBlank() ? null : rule.segment();
            scopes.computeIfAbsent(segment, key -> new HashMap<>())
                    .computeIfAbsent(rule.rank(), key -> new ArrayList<>()).add(status);
        }

        // 공통 조건은 모두 충족해야 한다. 공통 조건이 없으면 막는 것이 없다.
        JudgmentStatus commonStatus = scopes.containsKey(null) ? scopeStatus(scopes.get(null)) : ELIGIBLE;

        // 계층별 결과를 계산한다. 대상 계층이 따로 없으면 공통 조건 결과가 공고 결과다.
        var segmentResults = scopes.entrySet().stream()
                .filter(entry -> entry.getKey() != null)
                .map(entry -> scopeStatus(entry.getValue()))
                .toList();

        if (segmentResults.isEmpty()) {
            return commonStatus;
        }

        // 한 계층이라도 충족하면 된다. 공통 조건과 계층 결과를 함께 적용해 최종 상태를 정한다.
        return allOf(List.of(commonStatus, anyOf(segmentResults)));
        }

        // 한 범위(공통 또는 계층 하나)의 결과: 순위가 없는 조건은 모두 충족하고, 순위로 나뉜 조건은 한 순위만 충족하면 된다.
        private static JudgmentStatus scopeStatus(Map<Integer, List<JudgmentStatus>> byRank) {
            var results = new ArrayList<>(byRank.getOrDefault(null, List.of()));
            var rankResults = byRank.entrySet().stream()
                    .filter(entry -> entry.getKey() != null)
                    .map(entry -> allOf(entry.getValue()))
                    .toList();

            if (!rankResults.isEmpty()) {
                results.add(anyOf(rankResults));
            }

            return allOf(results);
        }

        // 여러 갈래(계층, 순위) 중 하나만 충족하면 되는 결과를 합친다.
        private static JudgmentStatus anyOf(List<JudgmentStatus> statuses) {
            // 한 갈래라도 충족하면 가능, 가능한 갈래는 없지만 미확정 갈래가 있으면 확인 필요다.
            return statuses.contains(ELIGIBLE) ? ELIGIBLE : statuses.contains(NEEDS_REVIEW) ? NEEDS_REVIEW : INELIGIBLE;
        }

        // 판정 전에 이 회원과 비교할 줄만 남긴다. (15, 16, 17번이 같은 결과를 내도록 JudgmentService에서 부른다.)
        // 기준 없음(NONE): 공고에 그 요건이 없다고 적힌 것이라 비교에서 뺀다.
        // 가구원 수, 자녀수, 맞벌이별로 펼쳐 저장된 상한 줄 (소득 등): 내 가구원 수의
        // 기본 줄(맞벌이 아님 · 자녀 0명) 하나만 남기고, 가산을 받으면 올라가는 가장 높은 한도를 looserAmount에 담는다.
        static List<Rule> selectRules(List<Rule> rules, Integer householdSize) {
            var selected = new ArrayList<Rule>();
            // 같은 계층 · 순위 · 조건의 렬친 줄끼리 묶인다.
            var expanded = new LinkedHashMap<String, List<Rule>>();
            for (Rule rule : rules) {
                if ("NONE".equals(rule.valueState())) {
                    continue;
                }
                if (isExpandedLimit(rule)) {
                    String key = rule.segment() + "|" + rule.rank() + "|" + rule.fieldCode();
                    expanded.computeIfAbsent(key, k -> new ArrayList<>()).add(rule);
                } else {
                    selected.add(rule);
                }
            }
            for (List<Rule> group : expanded.values()) {
                selected.addAll(pickRows(group, householdSize));
            }
            return selected;
        }

        // 가구원 수 · 자녀 수 · 맞벌이별로 나뉜 상환(_MAX) 줄인지
        private static boolean isExpandedLimit(Rule rule) {
            return "VALUE".equals(rule.valueState()) && rule.fieldCode() != null &&
                    rule.fieldCode().endsWith("_MAX") && (rule.householdSize() != null || rule.childTier() != null ||
                    rule.addonKind() != null);
        }

        // 펼친 줄 묶음에서 이 회원의 가구원 수에 맞는 기본 줄을 고른다.
        private static List<Rule> pickRows(List<Rule> group, Integer householdSize) {
            boolean bySize = group.stream().anyMatch(rule -> rule.householdSize() != null);
            List<Rule> sameSize = group;
            int size = 1;
            if (bySize) {
                if (householdSize == null) {
                    return List.of(unresolved(group.getFirst(), null));  // 가구원 수를 모르면 어느 줄인지 고를 수 없다.
                }
                // 표는 보통 9인까지라, 그보다 많으면 가장 큰 가구원 수 줄을 쓴다.
                int largest = group.stream().filter(rule -> rule.householdSize() != null)
                        .mapToInt(Rule::householdSize).max().orElse(householdSize);

                int target = Math.min(householdSize, largest);
                size = target;
                sameSize = group.stream().filter(rule -> Objects.equals(rule.householdSize(), target)).toList();
            }

            // 기본 줄 = 맞벌이 아님 · 자녀 0명. 가산이 없어서 가장 엄한 한도다.
            Rule base = sameSize.stream()
                    .filter(rule -> rule.addonKind() == null && (rule.childTier() == null ||
                            rule.childTier() == 0))
                    .findFirst().orElse(null);

            if (base == null || base.amount() == null) {
                return List.of(unresolved(group.getFirst(), null));
            }

            // 같은 가구원 수의 맞벌이. 자녀 줄 중 가장 높은 한도(기본 줄보다 높을 때만 담는다.)
            BigDecimal looser = sameSize.stream().map(Rule::amount).filter(Objects::nonNull)
                    .max(Comparator.naturalOrder()).orElse(base.amount());
            Rule chosen = new Rule(base.noticeId(),
                    base.segment(), base.rank(), base.fieldCode(),
                    base.inputCode(), null, "VALUE", base.amount(), base.text(),
                    base.incomeBasis(), null, null, base.verified(), base.display(),
                    looser.compareTo(base.amount()) > 0 ? looser : null);

            // 2인 이상 가구의 소득 기준은 세대 전체 소득인데, 기본 정보는 본인 월소득뿐이다.
            // 본인 소득만으로 한도를 넘으면 불가 (위 줄이 판정), 안넘으면 가족 소득을 더해 봐야하니 확인 필요(아래 줄)이다.
            if (bySize && size >= 2 && "MONTHLY_INCOME_MAX".equals(base.fieldCode())) {
                return List.of(chosen, unresolved(base, "가구원 소득 합산"));
            }
            return List.of(chosen);
        }

        // 고를 줄이 없거나 기본 정보로 확정할 수 없으면 확인필요로 남겨, 그 조건이 있다는 것은 화면에 보이게 한다.
        // label을 주면 화면(16번)에 그 이름으로 보인다. (예: 가구원 소득 합산)
        private static Rule unresolved(Rule rule, String label) {
            var display = rule.display();
            if (label != null && display != null) {
                display = new RuleDisplay(label, display.unit(), display.quote(), display.quotePage());
            }

            return new Rule(rule.noticeId(), rule.segment(), rule.rank(), rule.fieldCode(), rule.inputCode(),
                    null, "NEEDS_REVIEW", null, null, rule.incomeBasis(), null, null,
                    rule.verified(), display, null);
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
        // 신청 제한 사유와 참고 사항은 회원 입력과 비교하지 않는 안내라 통과로 본다.
        if (passesWithoutInput(rule)) {
            return ELIGIBLE;
        }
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

    // 회원 입력과 비교하지 않고 통과로 보는 줄이다. 조건 목록에는 그대로 보여 준다.
    // EXCLUSION: 해당하는 사람만 신청이 막히는 제한 사유(외국인, 불법양도·전대 이력, 중복 신청 등)
    // INFO: 신청을 막지 않는 안내(무주택 완화·예외, 입주 전까지 청약통장 가입 증명, 순위를 가르는 거주 지역 등)
    // 요건이 없다고 적힌 줄(NONE)은 selectRules가 판정 전에 빼므로 여기서 다루지 않는다.
    static boolean passesWithoutInput(Rule rule) {
        return "EXCLUSION".equals(rule.fieldCode()) || "INFO".equals(rule.fieldCode());
    }

    // 추가 답변에도 기본 판정과 같은 검증 상태와 단일 기준값 정책을 적용한다.
    // 순위(rank)는 evaluate에서 갈래로 나눠 보고, 소득 기준 이름(incomeBasis)이 있어도 금액이 원으로 계산돼 있어 비교할 수 있다.
    // 가구원 수 · 자녀 수 · 맞벌이로 나뉜 줄은 selectResults가 한 줄로 고른 뒤에만 비교한다.
    static boolean isComparable(Rule rule) {
        return rule.verified() && "VALUE".equals(rule.valueState()) && rule.fieldCode() != null
                && rule.addonKind() == null && rule.childTier() == null && rule.householdSize() == null;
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
        BigDecimal value = BigDecimal.valueOf(input.longValue());
        int comparison = value.compareTo(rule.amount());

        // MIN은 기준 이상, MAX는 기준 이하를 허용하므로 경계값도 충족한다.
        boolean matches = rule.fieldCode().endsWith("_MIN") ? comparison >= 0 : comparison <= 0;

        // 기본 한도는 넘었지만 맞벌이 · 자녀 가산 한도 안이면, 추가 정보에 따라 가능할 수 있어 확인 필요다.
        if (!matches && rule.looserAmount() != null && value.compareTo(rule.looserAmount()) <= 0) {
            return NEEDS_REVIEW;
        }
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
