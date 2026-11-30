package com.example.zipfit.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

// 근거 문구는 맞아도 판정에 쓰면 틀리는 규칙을 찾음 (값 정답 여부는 못 봄)
public class NoticeRuleChecker {

    private static final Set<String> LIMIT_FIELDS = Set.of(
            "MONTHLY_INCOME_MAX", "TOTAL_ASSETS_HOUSEHOLD_MAX", "TOTAL_ASSETS_SELF_MAX",
            "CAR_VALUE_HOUSEHOLD_MAX", "CAR_VALUE_SELF_MAX"); // 가구원 수·자녀 수로 갈리는 한도

    private static final Set<String> CHILD_TIER_FIELDS = Set.of(
            "TOTAL_ASSETS_HOUSEHOLD_MAX", "TOTAL_ASSETS_SELF_MAX",
            "CAR_VALUE_HOUSEHOLD_MAX", "CAR_VALUE_SELF_MAX"); // 자녀 0·1·2명 이상 세 칸이 함께 나오는 한도

    private static final Set<Integer> CHILD_TIERS = Set.of(0, 1, 2);

    // "3인 이상", "자녀 2명" 같은 조건이 설명에만 있는지
    private static final Pattern CONDITION_IN_TEXT = Pattern.compile("\\d+\\s*인\\s*이상|자녀");

    // 기준 이름에 붙은 "70%" 같은 숫자 (같은 기준인데 % 열만 다른 줄을 한 묶음으로 보려고 뗌)
    private static final Pattern PERCENT_IN_BASIS = Pattern.compile("\\d+(\\.\\d+)?\\s*%");

    // 같은 조건 줄 묶음 (계층 하나 기준)
    private record Key(String fieldCode, String segment, Integer rankNo, Integer householdSize,
                       String incomeBasis, boolean percent) {}

    // 자녀 칸 묶음: 표가 1인은 자녀 0명만, 3인 이상은 0·1·2명 이상을 둬서 가구원 수와 상관없이 합쳐 봄
    private record TierKey(String fieldCode, String segment, Integer rankNo) {}

    // 판정에 그대로 쓰면 위험한 점 목록, 비어 있으면 통과
    public static List<String> check(List<NoticeExtraction.Rule> rules) {
        List<String> problems = new ArrayList<>();
        Map<Key, Set<BigDecimal>> noChildValues = new LinkedHashMap<>(); // 자녀 수 없이 적힌 값들
        Map<TierKey, Set<Integer>> childTiers = new LinkedHashMap<>(); // 자녀 수가 적힌 칸들

        for (NoticeExtraction.Rule rule : rules) {
            if (!LIMIT_FIELDS.contains(rule.fieldCode()) || !"VALUE".equals(rule.valueState())
                    || rule.number() == null) {
                continue;
            }
            BigDecimal value = NoticeExtractService.toValueNum(rule.number(), rule.unit());
            boolean percent = "%".equals(rule.unit() == null ? null : rule.unit().strip());

            // 설명에만 조건이 있고 가구원 수·자녀 수 칸은 빈 경우
            if (rule.householdSize() == null && rule.childTier() == null
                    && rule.text() != null && CONDITION_IN_TEXT.matcher(rule.text()).find()) {
                problems.add("조건이 설명에만 있음: " + describe(rule));
            }

            for (String segment : NoticeExtractService.splitSegments(rule.segment())) {
                if (rule.childTier() == null) {
                    Key key = new Key(rule.fieldCode(), segment, rule.rankNo(), rule.householdSize(),
                            basisName(rule.incomeBasis()), percent);
                    noChildValues.computeIfAbsent(key, k -> new LinkedHashSet<>())
                            .add(value.stripTrailingZeros());
                } else {
                    TierKey key = new TierKey(rule.fieldCode(), segment, rule.rankNo());
                    childTiers.computeIfAbsent(key, k -> new LinkedHashSet<>()).add(rule.childTier());
                }
            }
        }

        // 같은 계층·가구원 수인데 자녀 수 없이 값이 여러 개면 어느 값을 쓸지 모름
        noChildValues.forEach((key, values) -> {
            if (values.size() > 1) {
                problems.add("자녀 수 없이 값이 " + values.size() + "개: " + describe(key) + " " + values);
            }
        });

        // 자산·자동차는 자녀 0·1·2명 이상 칸이 다 있어야 함
        childTiers.forEach((key, tiers) -> {
            if (CHILD_TIER_FIELDS.contains(key.fieldCode()) && !tiers.containsAll(CHILD_TIERS)) {
                Set<Integer> missing = new LinkedHashSet<>(CHILD_TIERS);
                missing.removeAll(tiers);
                problems.add("자녀 칸 빠짐 " + missing + ": " + key.fieldCode() + " seg=" + key.segment()
                        + " rank=" + key.rankNo());
            }
        });

        return problems;
    }

    // 고령자가 아닌 계층마다 소득 규칙이 한 줄은 있는지, 계층이 없는 공고도 소득 규칙이 있는지
    public static List<String> checkIncome(List<NoticeExtraction.Segment> segments, Map<String, String> names,
                                           List<NoticeExtraction.IncomeRule> incomeRules) {
        List<String> problems = new ArrayList<>();
        Set<String> covered = new LinkedHashSet<>();
        boolean common = false; // 모든 계층에 해당하는 소득 규칙이 있는지
        for (NoticeExtraction.IncomeRule rule : incomeRules) {
            for (String segment : NoticeExtractService.splitSegments(rule.segment())) {
                if (segment == null) {
                    common = true;
                } else {
                    covered.add(segment);
                }
            }
        }
        boolean needsIncome = segments.isEmpty();
        for (NoticeExtraction.Segment segment : segments) {
            if ("ELDERLY".equals(segment.group()) || segment.id() == null) {
                continue; // 고령자 계층은 나이 조건만 뽑음
            }
            needsIncome = true;
            String name = names.get(segment.id().strip());
            if (!common && name != null && !covered.contains(name)) {
                problems.add("소득 규칙 없는 계층: " + name);
            }
        }
        // 세대원으로 나눈 계층은 본인 소득만 1인 기준으로 보는데, 세대주와 같은 가구원 수별 규칙이면 금액이 틀림
        for (NoticeExtraction.IncomeRule rule : incomeRules) {
            boolean fixed = rule.fixedHouseholdSize() != null && rule.fixedHouseholdSize() > 0;
            if (!"VALUE".equals(rule.valueState()) || fixed) {
                continue;
            }
            for (String segment : NoticeExtractService.splitSegments(rule.segment())) {
                if (segment != null && segment.contains("세대원")) {
                    problems.add("세대원 계층인데 소득 규칙이 가구원 수별임: " + segment);
                }
            }
        }
        if (needsIncome && incomeRules.isEmpty()) {
            problems.add("소득 규칙이 한 줄도 없음");
        }
        return problems;
    }

    // 소득에는 자녀 가산이 있는데 자산·자동차 한도는 자녀 수 구분 없이 한 값만 뽑힌 계층을 찾음
    // (확인한 공고 3618·3649·3653은 소득과 자산·자동차의 자녀 가산이 함께 나옴)
    public static List<String> checkChildTiers(List<NoticeExtraction.Rule> rules,
                                               List<NoticeExtraction.IncomeRule> incomeRules) {
        Set<String> childGainSegments = new LinkedHashSet<>(); // 자녀 가산이 있는 소득 규칙의 계층 (null은 공통)
        for (NoticeExtraction.IncomeRule rule : incomeRules) {
            boolean childGain = (rule.childGain1() != null && rule.childGain1().signum() > 0)
                    || (rule.childGain2() != null && rule.childGain2().signum() > 0);
            if ("VALUE".equals(rule.valueState()) && childGain) {
                childGainSegments.addAll(NoticeExtractService.splitSegments(rule.segment()));
            }
        }
        Set<String> problems = new LinkedHashSet<>();
        for (NoticeExtraction.Rule rule : rules) {
            if (!CHILD_TIER_FIELDS.contains(rule.fieldCode()) || !"VALUE".equals(rule.valueState())
                    || rule.childTier() != null || rule.number() == null || rule.number().signum() <= 0) {
                continue; // 소유 불가(0)처럼 자녀 수와 상관없는 한도는 제외
            }
            for (String segment : NoticeExtractService.splitSegments(rule.segment())) {
                if (childGainSegments.contains(segment) || childGainSegments.contains(null)) {
                    problems.add("소득은 자녀 가산이 있는데 한도는 자녀 칸 없음: " + rule.fieldCode() + " seg=" + segment);
                }
            }
        }
        return new ArrayList<>(problems);
    }

    // 한 계층에 같은 선택형 조건이 값만 다르게 여러 줄이면 둘 다 충족해야 해서 아무도 통과하지 못함
    // (예: 신혼부부 계층에 MARRIED와 ENGAGED가 같이 있는 경우. 계층을 나눠 뽑아야 함)
    public static List<String> checkConflictingChoices(List<NoticeExtraction.Rule> rules) {
        Map<List<Object>, Set<String>> choices = new LinkedHashMap<>();
        for (NoticeExtraction.Rule rule : rules) {
            if (rule.fieldCode() == null || !rule.fieldCode().endsWith("_EQ") || !"VALUE".equals(rule.valueState())
                    || rule.text() == null) {
                continue;
            }
            for (String segment : NoticeExtractService.splitSegments(rule.segment())) {
                choices.computeIfAbsent(java.util.Arrays.asList(rule.fieldCode(), segment, rule.rankNo()),
                        k -> new LinkedHashSet<>()).add(rule.text().strip());
            }
        }
        List<String> problems = new ArrayList<>();
        choices.forEach((key, values) -> {
            if (values.size() > 1) {
                problems.add("한 계층에 같은 조건이 값만 다르게 여러 줄: " + key.get(0) + " seg=" + key.get(1) + " " + values);
            }
        });
        return problems;
    }

    // 총자산·자동차 한도는 공고문 금액을 그대로 옮기므로, 적힌 숫자가 원문에 있는지와 금액이 말이 되는 범위인지 봄
    // (근거 문구는 맞는데 숫자나 단위를 틀리게 적은 경우를 잡으려고. 범위는 확인한 공고 74건의 값보다 넉넉히 잡음)
    private static final BigDecimal ASSET_MIN = new BigDecimal("50000000"); // 5천만원
    private static final BigDecimal ASSET_MAX = new BigDecimal("1000000000"); // 10억원
    private static final BigDecimal CAR_MIN = new BigDecimal("20000000"); // 2천만원
    private static final BigDecimal CAR_MAX = new BigDecimal("100000000"); // 1억원

    // compactSource: 공백을 지운 공고문 전체 (NoticeExtractService.compact 결과)
    public static List<String> checkLimitAmounts(List<NoticeExtraction.Rule> rules, String compactSource) {
        Set<String> problems = new LinkedHashSet<>();
        for (NoticeExtraction.Rule rule : rules) {
            if (!CHILD_TIER_FIELDS.contains(rule.fieldCode()) || !"VALUE".equals(rule.valueState())
                    || rule.number() == null || rule.number().signum() == 0) {
                continue; // 0은 소유 불가
            }
            String where = rule.fieldCode() + " seg=" + rule.segment() + " " + rule.number().toPlainString()
                    + Objects.toString(rule.unit(), "");
            BigDecimal won = NoticeAmountConverter.toWon(rule.number(), rule.unit());
            if (won == null) {
                problems.add("한도 금액의 단위를 모름: " + where);
                continue;
            }
            boolean car = rule.fieldCode().startsWith("CAR_VALUE");
            BigDecimal min = car ? CAR_MIN : ASSET_MIN;
            BigDecimal max = car ? CAR_MAX : ASSET_MAX;
            if (won.compareTo(min) < 0 || won.compareTo(max) > 0) {
                problems.add("한도 금액이 범위 밖: " + where);
            }
            if (!numberInSource(rule.number(), compactSource)) {
                problems.add("한도 금액이 원문에 없음: " + where);
            }
        }
        return new ArrayList<>(problems);
    }

    // "34,500"이나 "34500", 소수면 "45.42"로 원문에 적혀 있는지
    private static boolean numberInSource(BigDecimal number, String compactSource) {
        BigDecimal value = number.stripTrailingZeros();
        String plain = value.toPlainString();
        if (compactSource.contains(plain)) {
            return true;
        }
        if (value.scale() > 0) {
            return false; // 소수는 쉼표 없이만 비교
        }
        return compactSource.contains(String.format("%,d", value.longValueExact()));
    }

    private static final int REGION_TEXT_LENGTH = 200; // eligibility_rule.value_text 칸 길이

    // 거주 지역 조건은 지역 이름이 한 줄에 다 들어 있어야 판정에서 회원 거주지와 비교할 수 있음
    // (칸 길이를 넘으면 잘려서 뒤쪽 지역에 사는 사람이 불충족으로 나옴)
    public static List<String> checkRegions(List<NoticeExtraction.Rule> rules) {
        List<String> problems = new ArrayList<>();
        for (NoticeExtraction.Rule rule : rules) {
            if (!"RESIDENCE_REGION_EQ".equals(rule.fieldCode()) || !"VALUE".equals(rule.valueState())) {
                continue;
            }
            String text = rule.text() == null ? "" : rule.text().strip();
            if (text.isEmpty()) {
                problems.add("거주 지역 이름이 빔: seg=" + rule.segment());
            } else if (text.length() > REGION_TEXT_LENGTH) {
                problems.add("거주 지역 이름이 " + REGION_TEXT_LENGTH + "자를 넘음: seg=" + rule.segment());
            }
        }
        return problems;
    }

    // 값이 완전히 같은 줄은 하나만 남김 (근거 문구·쪽 번호만 다른 줄 포함)
    public static List<NoticeExtraction.Rule> dedupe(List<NoticeExtraction.Rule> rules) {
        Map<List<Object>, NoticeExtraction.Rule> unique = new LinkedHashMap<>();
        for (NoticeExtraction.Rule rule : rules) {
            List<Object> key = java.util.Arrays.asList(rule.fieldCode(), rule.segment(), rule.rankNo(),
                    rule.householdSize(), rule.childTier(), rule.incomeBasis(), rule.valueState(),
                    rule.number() == null ? null : rule.number().stripTrailingZeros(), rule.unit(), rule.text());
            unique.putIfAbsent(key, rule);
        }
        return new ArrayList<>(unique.values());
    }

    private static String basisName(String incomeBasis) {
        return incomeBasis == null ? null : PERCENT_IN_BASIS.matcher(incomeBasis).replaceAll("").strip();
    }

    private static String describe(NoticeExtraction.Rule rule) {
        return rule.fieldCode() + " seg=" + rule.segment() + " " + rule.number() + Objects.toString(rule.unit(), "")
                + " (" + rule.text() + ")";
    }

    private static String describe(Key key) {
        return key.fieldCode() + " seg=" + key.segment() + " rank=" + key.rankNo() + " hh=" + key.householdSize();
    }
}
