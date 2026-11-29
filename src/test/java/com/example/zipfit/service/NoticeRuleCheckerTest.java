package com.example.zipfit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class NoticeRuleCheckerTest {

    private static NoticeExtraction.Rule rule(String field, String segment, Integer hh, Integer child,
                                              String number, String unit, String text) {
        return new NoticeExtraction.Rule(field, segment, null, hh, child, null, "VALUE",
                number == null ? null : new BigDecimal(number), unit, text, "근거", 1);
    }

    @Test
    void 가구원수별_자녀별_값이_다_있으면_통과한다() {
        List<NoticeExtraction.Rule> rules = List.of(
                rule("MONTHLY_INCOME_MAX", "청년", 1, null, "120", "%", "1인 가구"),
                rule("MONTHLY_INCOME_MAX", "청년", 3, 0, "100", "%", null),
                rule("MONTHLY_INCOME_MAX", "청년", 3, 1, "110", "%", null),
                rule("TOTAL_ASSETS_HOUSEHOLD_MAX", "청년", null, 0, "34500", "만원", null),
                rule("TOTAL_ASSETS_HOUSEHOLD_MAX", "청년", null, 1, "37900", "만원", null),
                rule("TOTAL_ASSETS_HOUSEHOLD_MAX", "청년", null, 2, "41300", "만원", null));
        assertEquals(List.of(), NoticeRuleChecker.check(rules));
    }

    @Test
    void 같은_가구원수에_자녀수_없이_값이_여러개면_잡는다() {
        // 3649: 표의 70·80·90% 열을 자녀 수 없이 1인 한도로 옮긴 경우
        List<NoticeExtraction.Rule> rules = List.of(
                rule("MONTHLY_INCOME_MAX", null, 1, null, "2669354", "원", null),
                rule("MONTHLY_INCOME_MAX", null, 1, null, "3050690", "원", null));
        List<String> problems = NoticeRuleChecker.check(rules);
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).startsWith("자녀 수 없이 값이 2개"));
    }

    @Test
    void 기준_이름에_퍼센트만_다른_줄도_같은_묶음으로_본다() {
        // 3649 pdf-2: % 열 값이 incomeBasis 글자로 들어간 경우
        List<NoticeExtraction.Rule> rules = List.of(
                new NoticeExtraction.Rule("MONTHLY_INCOME_MAX", null, null, 1, null, "도시근로자 월평균소득 70%",
                        "VALUE", new BigDecimal("2669354"), "원", null, "근거", 1),
                new NoticeExtraction.Rule("MONTHLY_INCOME_MAX", null, null, 1, null, "도시근로자 월평균소득 90%",
                        "VALUE", new BigDecimal("3432027"), "원", null, "근거", 1));
        assertEquals(1, NoticeRuleChecker.check(rules).size());
    }

    @Test
    void 자산_자녀칸은_가구원수와_상관없이_합쳐_본다() {
        // 원문 표: 1인은 자녀 0명만, 2인은 0·1명, 3인 이상은 0·1·2명 이상
        List<NoticeExtraction.Rule> rules = List.of(
                rule("TOTAL_ASSETS_HOUSEHOLD_MAX", "청년", 1, 0, "34500", "만원", null),
                rule("TOTAL_ASSETS_HOUSEHOLD_MAX", "청년", 2, 1, "37900", "만원", null),
                rule("TOTAL_ASSETS_HOUSEHOLD_MAX", "청년", 3, 2, "41300", "만원", null));
        assertEquals(List.of(), NoticeRuleChecker.check(rules));
    }

    @Test
    void 퍼센트와_금액은_따로_본다() {
        List<NoticeExtraction.Rule> rules = List.of(
                rule("MONTHLY_INCOME_MAX", null, 1, null, "120", "%", null),
                rule("MONTHLY_INCOME_MAX", null, 1, null, "4576036", "원", null));
        assertEquals(List.of(), NoticeRuleChecker.check(rules));
    }

    @Test
    void 자산_자녀칸이_빠지면_잡는다() {
        List<NoticeExtraction.Rule> rules = List.of(
                rule("TOTAL_ASSETS_HOUSEHOLD_MAX", "고령자", null, 0, "34500", "만원", null),
                rule("TOTAL_ASSETS_HOUSEHOLD_MAX", "고령자", null, 2, "41300", "만원", null));
        List<String> problems = NoticeRuleChecker.check(rules);
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).startsWith("자녀 칸 빠짐 [1]"));
    }

    @Test
    void 조건이_설명에만_있으면_잡는다() {
        List<NoticeExtraction.Rule> rules = List.of(
                rule("MONTHLY_INCOME_MAX", "차", null, null, "70", "%", "3인 이상 자녀 2명 이상"));
        List<String> problems = NoticeRuleChecker.check(rules);
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).startsWith("조건이 설명에만 있음"));
    }

    @Test
    void 쉼표로_묶인_계층은_계층마다_따로_본다() {
        List<NoticeExtraction.Rule> rules = List.of(
                rule("MONTHLY_INCOME_MAX", "청년,고령자", 2, null, "110", "%", null),
                rule("MONTHLY_INCOME_MAX", "고령자", 2, null, "100", "%", null));
        List<String> problems = NoticeRuleChecker.check(rules);
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).contains("seg=고령자"));
    }

    @Test
    void 값이_같은_줄은_하나만_남긴다() {
        List<NoticeExtraction.Rule> rules = List.of(
                rule("MONTHLY_INCOME_MAX", "청년", 1, null, "120", "%", null),
                rule("MONTHLY_INCOME_MAX", "청년", 1, null, "120.0", "%", null),
                rule("MONTHLY_INCOME_MAX", "청년", 2, null, "110", "%", null));
        assertEquals(2, NoticeRuleChecker.dedupe(rules).size());
    }

    private static NoticeExtraction.Rule limit(String field, String number, String unit) {
        return new NoticeExtraction.Rule(field, null, null, null, null, null, "VALUE",
                number == null ? null : new BigDecimal(number), unit, null, "근거", 1);
    }

    private static final String LIMIT_SOURCE = NoticeExtractService.compact(
            "총자산가액 ( 34,500 )만원 이하 자동차가액 45,420,000원 이하 총자산 345백만원 자동차 45.42백만원");

    @Test
    void 공고문에_적힌_한도_금액은_통과한다() {
        List<NoticeExtraction.Rule> rules = List.of(
                limit("TOTAL_ASSETS_HOUSEHOLD_MAX", "34500", "만원"),
                limit("CAR_VALUE_HOUSEHOLD_MAX", "45420000", "원"),
                limit("TOTAL_ASSETS_SELF_MAX", "345", "백만원"),
                limit("CAR_VALUE_SELF_MAX", "45.42", "백만원"),
                limit("CAR_VALUE_SELF_MAX", "0", "원")); // 소유 불가
        assertEquals(List.of(), NoticeRuleChecker.checkLimitAmounts(rules, LIMIT_SOURCE));
    }

    @Test
    void 단위를_틀리게_적어_범위를_벗어난_한도를_잡는다() {
        // 34,500만원을 34,500원으로 적은 경우: 숫자는 원문에 있지만 금액이 말이 안 됨
        List<String> problems = NoticeRuleChecker.checkLimitAmounts(
                List.of(limit("TOTAL_ASSETS_HOUSEHOLD_MAX", "34500", "원")), LIMIT_SOURCE);
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).startsWith("한도 금액이 범위 밖"));
    }

    @Test
    void 원문에_없는_숫자로_적은_한도를_잡는다() {
        // 34,500을 35,400으로 잘못 옮긴 경우: 범위 안이지만 원문에 없는 숫자
        List<String> problems = NoticeRuleChecker.checkLimitAmounts(
                List.of(limit("TOTAL_ASSETS_HOUSEHOLD_MAX", "35400", "만원")), LIMIT_SOURCE);
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).startsWith("한도 금액이 원문에 없음"));
    }

    @Test
    void 거주_지역_이름이_비었거나_칸_길이를_넘으면_잡는다() {
        var fine = rule("RESIDENCE_REGION_EQ", null, null, null, null, null, "부산광역시 수영구, 부산광역시 해운대구");
        var blank = rule("RESIDENCE_REGION_EQ", null, null, null, null, null, " ");
        var tooLong = rule("RESIDENCE_REGION_EQ", null, null, null, null, null, "서울특별시 강동구, ".repeat(20));

        assertEquals(List.of(), NoticeRuleChecker.checkRegions(List.of(fine)));
        assertTrue(NoticeRuleChecker.checkRegions(List.of(blank)).get(0).startsWith("거주 지역 이름이 빔"));
        assertTrue(NoticeRuleChecker.checkRegions(List.of(tooLong)).get(0).startsWith("거주 지역 이름이 200자를 넘음"));
    }

    @Test
    void 모르는_단위의_한도를_잡는다() {
        List<String> problems = NoticeRuleChecker.checkLimitAmounts(
                List.of(limit("CAR_VALUE_HOUSEHOLD_MAX", "4542", "억")), LIMIT_SOURCE);
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).startsWith("한도 금액의 단위를 모름"));
    }
}
