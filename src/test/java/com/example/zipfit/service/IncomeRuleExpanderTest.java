package com.example.zipfit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class IncomeRuleExpanderTest { // 소득 규칙을 금액 줄로 펼치고 공고문 표와 대조하는지 확인

    private static final String BASIS = "도시근로자 가구원수별 가구당 월평균소득";

    private static BigDecimal n(String value) {
        return value == null ? null : new BigDecimal(value);
    }

    // 기준 %, 1인·2인 가산, 자녀 1명·2명 가산, 맞벌이 기준 %
    private static NoticeExtraction.IncomeRule rule(String state, String basis, Integer year, String base,
                                                    String g1, String g2, String c1, String c2, String dual) {
        return new NoticeExtraction.IncomeRule("청년", null, state, basis, year, n(base),
                n(g1), n(g2), n(c1), n(c2), n(dual), 0, "", "월평균소득의 100% 이하", 3);
    }

    private static IncomeRuleExpander.Row find(List<IncomeRuleExpander.Row> rows, int size, Integer tier, String addon) {
        return rows.stream().filter(r -> r.rule().householdSize() == size
                        && java.util.Objects.equals(r.rule().childTier(), tier)
                        && java.util.Objects.equals(r.addonKind(), addon))
                .findFirst().orElseThrow();
    }

    @Test
    void 가산을_더해_가구원수별_금액으로_펼친다() {
        // 3653 청년: 기준 100%, 1인 +20, 2인 +10, 자녀 1명 +10, 2명 이상 +20
        String source = "1인4,576,036원이하120%2인6,452,897원이하110%3인8,168,429원이하100%";
        var result = IncomeRuleExpander.expand(rule("VALUE", BASIS, 2025, "100", "20", "10", "10", "20", null), source);

        assertEquals(List.of(), result.problems());
        var one = find(result.rows(), 1, 0, null);
        assertEquals(new BigDecimal("4576036"), one.rule().number());
        assertEquals("120%", one.rule().text());
        assertEquals("원", one.rule().unit());
        assertTrue(one.amountOk());
        assertEquals(new BigDecimal("7039524"), find(result.rows(), 2, 1, null).rule().number()); // 2인 120%
        // 1인 가구에 자녀 칸은 없고, 2인 가구에 자녀 2명 이상 칸도 없음
        assertTrue(result.rows().stream().noneMatch(r -> r.rule().householdSize() == 1 && r.rule().childTier() != 0));
        assertTrue(result.rows().stream().noneMatch(r -> r.rule().householdSize() == 2 && r.rule().childTier() == 2));
    }

    @Test
    void 공고문_표에_없는_7인_이상은_미확인으로_둔다() {
        String source = "4,576,036원이하";
        var result = IncomeRuleExpander.expand(rule("VALUE", BASIS, 2025, "100", "20", "10", "0", "0", null), source);

        var seven = find(result.rows(), 7, null, null);
        assertEquals(new BigDecimal("10485541"), seven.rule().number());
        assertFalse(seven.amountOk());
    }

    @Test
    void 반올림은_0점5원을_올린다() {
        // 3618 차목: 3인 50% = 4,084,214.5 -> 공고문 4,084,215
        String source = "3인4,084,215원이하";
        var result = IncomeRuleExpander.expand(rule("VALUE", BASIS, 2025, "50", "20", "10", "0", "0", null), source);

        var three = find(result.rows(), 3, null, null);
        assertEquals(new BigDecimal("4084215"), three.rule().number());
        assertTrue(three.amountOk());
    }

    @Test
    void 공고문이_버림한_금액을_적었으면_그_금액을_저장한다() {
        String source = "1인3,432,027원3인4,084,214원이하"; // 1인 90%로 표가 있음을 알리고, 3인 50%는 버림 값
        var result = IncomeRuleExpander.expand(rule("VALUE", BASIS, 2025, "50", "40", "10", "0", "0", null), source);

        var three = find(result.rows(), 3, null, null);
        assertEquals(new BigDecimal("4084214"), three.rule().number());
        assertTrue(three.amountOk());
    }

    @Test
    void 맞벌이_기준은_2인부터_따로_펼친다() {
        // 3653 신혼: 기준 100%, 맞벌이 120%, 2인 +10
        String source = "2인6,452,897원이하7,626,151원이하";
        var result = IncomeRuleExpander.expand(rule("VALUE", BASIS, 2025, "100", "20", "10", "0", "0", "120"), source);

        var dual = find(result.rows(), 2, null, IncomeRuleExpander.DUAL_INCOME);
        assertEquals(new BigDecimal("7626151"), dual.rule().number()); // 2인 130%
        assertTrue(result.rows().stream().noneMatch(r -> r.addonKind() != null && r.rule().householdSize() == 1));
    }

    @Test
    void 표는_있는데_금액이_하나도_안_맞으면_문제로_남긴다() {
        String source = "1인4,576,036원이하"; // 120% 표
        var result = IncomeRuleExpander.expand(rule("VALUE", BASIS, 2025, "33", "0", "0", "0", "0", null), source);

        assertEquals(1, result.problems().size());
    }

    @Test
    void 공고문에_표가_없으면_계산은_하되_미확인으로_둔다() {
        var result = IncomeRuleExpander.expand(rule("VALUE", BASIS, 2025, "70", "20", "10", "0", "0", null), "금액표없음");

        assertEquals(List.of(), result.problems());
        assertEquals(8, result.rows().size());
        assertTrue(result.rows().stream().noneMatch(IncomeRuleExpander.Row::amountOk));
    }

    @Test
    void 기준_연도를_모르고_표도_없으면_확인_필요_한_줄만_남긴다() {
        var result = IncomeRuleExpander.expand(rule("VALUE", BASIS, null, "70", "20", "10", "0", "0", null), "금액표없음");

        assertEquals(1, result.rows().size());
        var row = result.rows().get(0).rule();
        assertEquals("NEEDS_REVIEW", row.valueState());
        assertEquals("%", row.unit());
        assertEquals(new BigDecimal("70"), row.number());
        assertNull(row.householdSize());
    }

    @Test
    void 가구원_수와_상관없는_기준은_가구원_수_없는_한_줄이_된다() {
        // 3653 청년 세대원: 본인 소득만 1인 가구 기준 120%
        var fixed = new NoticeExtraction.IncomeRule("청년(세대원)", null, "VALUE", BASIS, 2025, n("100"),
                n("20"), n("10"), n("10"), n("20"), null, 1, "", "월평균소득의 100% 이하", 3);
        var result = IncomeRuleExpander.expand(fixed, "세대원(본인)1인4,576,036원이하120%");

        assertEquals(List.of(), result.problems());
        assertEquals(1, result.rows().size());
        var row = result.rows().get(0);
        assertEquals(new BigDecimal("4576036"), row.rule().number());
        assertNull(row.rule().householdSize());
        assertNull(row.rule().childTier());
        assertEquals("120% (1인 가구 기준)", row.rule().text());
        assertTrue(row.amountOk());
    }

    @Test
    void 기준_중위소득은_계산하지_않는다() {
        var result = IncomeRuleExpander.expand(rule("VALUE", "기준 중위소득", 2025, "150", "0", "0", "0", "0", null), "");

        assertEquals(1, result.rows().size());
        assertEquals("NEEDS_REVIEW", result.rows().get(0).rule().valueState());
    }

    @Test
    void 기준_없음과_계산_불가는_상태만_남긴다() {
        var none = IncomeRuleExpander.expand(rule("NONE", "", null, null, "0", "0", "0", "0", null), "");
        var review = IncomeRuleExpander.expand(rule("NEEDS_REVIEW", "", null, null, "0", "0", "0", "0", null), "");

        assertEquals("NONE", none.rows().get(0).rule().valueState());
        assertEquals("NEEDS_REVIEW", review.rows().get(0).rule().valueState());
        assertNull(none.rows().get(0).rule().number());
    }
}
