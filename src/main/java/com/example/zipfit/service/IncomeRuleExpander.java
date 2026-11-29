package com.example.zipfit.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// 소득 규칙(기준 % + 가산 %p)을 가구원 수·자녀 수별 금액 줄로 펼치고, 계산 금액을 공고문 표와 대조함
final class IncomeRuleExpander {
    static final String FIELD_CODE = "MONTHLY_INCOME_MAX";
    static final String DUAL_INCOME = "DUAL_INCOME"; // 맞벌이 기준으로 계산한 줄의 addon_kind

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final int TABLE_HOUSEHOLD = 6; // 공고문 표는 보통 6인까지만 있음
    private static final int[] COMMON_PERCENTS = {50, 60, 70, 80, 90, 100, 110, 120, 130, 140, 150};

    // 저장할 줄 하나. amountOk가 false면 계산 금액을 공고문에서 확인하지 못한 줄
    record Row(NoticeExtraction.Rule rule, String addonKind, boolean amountOk) {}

    record Result(List<Row> rows, List<String> problems) {}

    private IncomeRuleExpander() {
    }

    // compactSource: 공백을 지운 공고문 전체 (NoticeExtractService.compact 결과)
    // table: DB의 income_standard 표에서 읽은 소득 기준표
    static Result expand(NoticeExtraction.IncomeRule rule, String compactSource, IncomeBaseTable table) {
        List<Row> rows = new ArrayList<>();
        List<String> problems = new ArrayList<>();

        // 기준 없음(NONE)이나 계산 규칙으로 못 적은 규칙은 금액 없이 한 줄만 남김
        if (!"VALUE".equals(rule.valueState()) || rule.basePercent() == null) {
            String state = "NONE".equals(rule.valueState()) ? "NONE" : "NEEDS_REVIEW";
            rows.add(new Row(single(rule, state), null, true));
            return new Result(rows, problems);
        }
        // 기준표가 없는 소득 기준(수급자 소득인정액 등)은 %만 남기고 확인 필요로
        String basis = IncomeBaseTable.basisCode(rule.incomeBasis());
        if (basis == null) {
            rows.add(new Row(single(rule, "NEEDS_REVIEW"), null, true));
            return new Result(rows, problems);
        }

        // 공고문 표와 맞는 연도를 먼저 찾고, 표가 없으면 모델이 읽은 연도를 씀
        Integer year = table.years(basis).stream()
                .filter(y -> hasTable(table, basis, y, compactSource)).findFirst().orElse(null);
        boolean tableInNotice = year != null;
        if (year == null && table.hasYear(basis, rule.baseYear())) {
            year = rule.baseYear();
        }
        if (year == null) { // 기준 연도를 모르거나 그 연도 표가 DB에 없으면 계산하지 않음
            rows.add(new Row(single(rule, "NEEDS_REVIEW"), null, true));
            return new Result(rows, problems);
        }

        // 가구원 수와 상관없이 한 기준만 적용하는 규칙(세대원인 청년의 본인 소득 등)은 가구원 수 없는 한 줄로 저장
        Integer fixed = rule.fixedHouseholdSize();
        if (fixed != null && fixed >= 1 && fixed <= IncomeBaseTable.MAX_HOUSEHOLD) {
            BigDecimal percent = rule.basePercent().add(householdGain(rule, fixed));
            Amount amount = amount(table, basis, year, fixed, percent, compactSource);
            rows.add(new Row(new NoticeExtraction.Rule(FIELD_CODE, rule.segment(), rule.rankNo(), null, null,
                    rule.incomeBasis(), "VALUE", amount.value(), "원",
                    percentText(percent) + " (" + fixed + "인 가구 기준)", rule.quote(), page(rule)), null, amount.found()));
            if (tableInNotice && !amount.found()) {
                problems.add("소득 금액이 공고문 표와 안 맞음: seg=" + rule.segment() + " " + fixed + "인 기준 "
                        + percentText(percent));
            }
            return new Result(rows, problems);
        }

        boolean childTiers = positive(rule.childGain1()) || positive(rule.childGain2());
        int foundInTable = 0; // 일반 기준의 6인 이하 줄 중 공고문에서 찾은 수
        // 가산 묶음(자녀 1명, 자녀 2명 이상, 맞벌이)마다 6인 이하 줄 수와 그중 공고문에서 찾은 수
        Map<String, int[]> gainGroups = new LinkedHashMap<>();
        for (boolean dual : new boolean[]{false, true}) {
            BigDecimal base = dual ? rule.dualIncomeBasePercent() : rule.basePercent();
            if (base == null) {
                continue;
            }
            for (int size = dual ? 2 : 1; size <= IncomeBaseTable.MAX_HOUSEHOLD; size++) { // 맞벌이는 2인부터
                for (Integer tier : childTiers ? new Integer[]{0, 1, 2} : new Integer[]{null}) {
                    if (tier != null && size < tier + 1) {
                        continue; // 자녀 1명이면 2인 이상, 2명 이상이면 3인 이상 가구만 가능
                    }
                    BigDecimal percent = base.add(householdGain(rule, size))
                            .add(tier == null || tier == 0 ? BigDecimal.ZERO
                                    : tier == 1 ? zeroIfNull(rule.childGain1()) : zeroIfNull(rule.childGain2()));
                    Amount amount = amount(table, basis, year, size, percent, compactSource);
                    boolean found = amount.found();
                    if (found && !dual && size <= TABLE_HOUSEHOLD) {
                        foundInTable++;
                    }
                    String gainGroup = dual ? "맞벌이" : tier != null && tier == 1 ? "자녀 1명 가산"
                            : tier != null && tier == 2 ? "자녀 2명 이상 가산" : null;
                    if (gainGroup != null && size <= TABLE_HOUSEHOLD) {
                        int[] count = gainGroups.computeIfAbsent(gainGroup, key -> new int[2]);
                        count[0]++;
                        if (found) count[1]++;
                    }
                    rows.add(new Row(new NoticeExtraction.Rule(FIELD_CODE, rule.segment(), rule.rankNo(),
                            size, tier, rule.incomeBasis(), "VALUE", amount.value(), "원",
                            percentText(percent), rule.quote(), page(rule)),
                            dual ? DUAL_INCOME : null, found));
                }
            }
        }
        // 공고문에 표는 있는데 이 규칙의 금액이 하나도 안 맞으면 %나 가산을 잘못 읽은 것
        if (tableInNotice && foundInTable == 0) {
            problems.add("소득 금액이 공고문 표와 하나도 안 맞음: seg=" + rule.segment() + " rank=" + rule.rankNo()
                    + " 기준 " + rule.basePercent() + "%");
        }
        // 기본 금액은 표와 맞는데 가산을 붙인 금액만 하나도 없으면, 공고문에 없는 가산을 붙였을 수 있어 사람이 봐야 함 (3670)
        if (tableInNotice && foundInTable > 0) {
            gainGroups.forEach((name, count) -> {
                if (count[1] == 0) {
                    problems.add("소득 " + name + " 금액이 공고문 표에 하나도 없음: seg=" + rule.segment()
                            + " rank=" + rule.rankNo() + " (" + count[0] + "줄)");
                }
            });
        }
        return new Result(rows, problems);
    }

    // 기준표 금액 x %. 공고문에 적힌 금액을 우선 쓰고, 못 찾으면 계산값을 넣되 확인 안 된 금액으로 표시
    private record Amount(BigDecimal value, boolean found) {}

    private static Amount amount(IncomeBaseTable table, String basis, int year, int size, BigDecimal percent,
                                 String compactSource) {
        BigDecimal exact = BigDecimal.valueOf(table.base(basis, year, size)).multiply(percent);
        BigDecimal rounded = exact.divide(HUNDRED, 0, RoundingMode.HALF_UP); // 공고문 표는 0.5원을 올림
        if (inSource(rounded, compactSource)) {
            return new Amount(rounded, true);
        }
        BigDecimal floored = exact.divide(HUNDRED, 0, RoundingMode.DOWN); // 버림해서 적은 공고문 대비
        return inSource(floored, compactSource) ? new Amount(floored, true) : new Amount(rounded, false);
    }

    // 1인·2인 가구가 더 받는 가산
    private static BigDecimal householdGain(NoticeExtraction.IncomeRule rule, int size) {
        return size == 1 ? zeroIfNull(rule.householdGain1())
                : size == 2 ? zeroIfNull(rule.householdGain2()) : BigDecimal.ZERO;
    }

    private static String percentText(BigDecimal percent) {
        return percent.stripTrailingZeros().toPlainString() + "%";
    }

    // 금액으로 펼치지 않는 규칙의 한 줄. %가 있으면 숫자로 남김
    private static NoticeExtraction.Rule single(NoticeExtraction.IncomeRule rule, String state) {
        boolean hasPercent = rule.basePercent() != null;
        String note = rule.note() == null || rule.note().isBlank() ? null : rule.note();
        return new NoticeExtraction.Rule(FIELD_CODE, rule.segment(), rule.rankNo(), null, null,
                blankToNull(rule.incomeBasis()), state, hasPercent ? rule.basePercent() : null,
                hasPercent ? "%" : null, note, rule.quote(), page(rule));
    }

    // 공고문에 이 연도 기준표의 금액이 하나라도 있는지
    private static boolean hasTable(IncomeBaseTable table, String basis, int year, String compactSource) {
        for (int size = 1; size <= TABLE_HOUSEHOLD; size++) {
            for (int percent : COMMON_PERCENTS) {
                BigDecimal amount = BigDecimal.valueOf(table.base(basis, year, size))
                        .multiply(BigDecimal.valueOf(percent)).divide(HUNDRED, 0, RoundingMode.HALF_UP);
                if (inSource(amount, compactSource)) {
                    return true;
                }
            }
        }
        return false;
    }

    // "4,576,036"이나 "4576036"으로 공고문에 적혀 있는지
    private static boolean inSource(BigDecimal amount, String compactSource) {
        long value = amount.longValueExact();
        return compactSource.contains(String.format("%,d", value)) || compactSource.contains(Long.toString(value));
    }

    private static Integer page(NoticeExtraction.IncomeRule rule) {
        return rule.quotePage() == null || rule.quotePage() <= 0 ? null : rule.quotePage(); // 0은 모름
    }

    private static boolean positive(BigDecimal value) {
        return value != null && value.signum() > 0;
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
