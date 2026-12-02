package com.example.zipfit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class NoticeExtractPrepareTest { // 모델 답을 저장할 줄로 정리하는 단계 확인

    private static final String SOURCE = NoticeExtractService.compact(
            "청년 계층 총자산 25,100만원 이하 월평균소득의 100% 이하 1인 4,576,036원 이하 만 65세 이상");

    private static NoticeExtraction.Segment segment(String id, String name, String group) {
        return new NoticeExtraction.Segment(id, name, group);
    }

    private static NoticeExtraction.Rule asset(String segment) {
        return new NoticeExtraction.Rule("TOTAL_ASSETS_HOUSEHOLD_MAX", segment, null, null, null, null, "VALUE",
                new BigDecimal("25100"), "만원", null, "25,100만원 이하", 2);
    }

    private static NoticeExtraction.Rule age(String segment) {
        return new NoticeExtraction.Rule("AGE_MIN", segment, null, null, null, null, "VALUE",
                new BigDecimal("65"), "세", null, "만 65세 이상", 2);
    }

    private static NoticeExtraction.IncomeRule income(String segment) {
        return new NoticeExtraction.IncomeRule(segment, null, "VALUE", "도시근로자 가구원수별 가구당 월평균소득", 2025,
                new BigDecimal("100"), new BigDecimal("20"), new BigDecimal("10"), BigDecimal.ZERO, BigDecimal.ZERO,
                null, 0, "", "월평균소득의 100% 이하", 2);
    }

    @Test
    void 계층_번호를_이름으로_바꾸고_소득을_금액_줄로_펼친다() {
        var extraction = new NoticeExtraction("2026-11-12",
                List.of(segment("S1", "3-2. 청년 계층", "YOUTH"), segment("S2", "3-4. 고령자", "ELDERLY")),
                List.of(asset("S1"), age("S2")), List.of(income("S1")));

        var prepared = NoticeExtractService.prepare(extraction, SOURCE, IncomeTestTables.table());

        assertEquals(List.of(), prepared.problems());
        assertEquals(List.of(), prepared.notFound());
        assertTrue(prepared.passed());
        assertEquals("3-2. 청년 계층", prepared.rules().get(0).segment());
        assertEquals("3-4. 고령자", prepared.rules().get(1).segment());
        assertEquals(8, prepared.incomeRows().size()); // 1인~8인
        assertEquals("3-2. 청년 계층", prepared.incomeRows().get(0).rule().segment());
        assertTrue(prepared.incomeRows().get(0).amountOk()); // 1인 120% = 4,576,036원이 원문에 있음
    }

    @Test
    void 여러_계층_번호는_쉼표로_이은_이름이_된다() {
        var names = NoticeExtractService.segmentNames(
                List.of(segment("S1", "대학생", "STUDENT"), segment("S2", "신혼부부, 한부모가족", "NEWLYWED")),
                new java.util.ArrayList<>());
        var problems = new java.util.ArrayList<String>();

        assertEquals("대학생,신혼부부· 한부모가족", NoticeExtractService.resolveSegment("S1, S2", names, problems));
        assertNull(NoticeExtractService.resolveSegment(null, names, problems));
        assertEquals(List.of(), problems);
    }

    @Test
    void 목록에_없는_계층_번호는_문제로_남긴다() {
        var extraction = new NoticeExtraction(null, List.of(segment("S1", "청년", "YOUTH")),
                List.of(asset("S9")), List.of(income("S1")));

        var prepared = NoticeExtractService.prepare(extraction, SOURCE, IncomeTestTables.table());

        assertEquals(List.of("계층 목록에 없는 번호: S9"), prepared.problems());
        assertFalse(prepared.passed());
    }

    @Test
    void 고령자가_아닌_계층에_소득_규칙이_없으면_문제로_남긴다() {
        var extraction = new NoticeExtraction(null,
                List.of(segment("S1", "청년", "YOUTH"), segment("S2", "대학생", "STUDENT"),
                        segment("S3", "고령자", "ELDERLY")),
                List.of(asset("S1,S2"), age("S3")), List.of(income("S1")));

        var prepared = NoticeExtractService.prepare(extraction, SOURCE, IncomeTestTables.table());

        assertEquals(List.of("소득 규칙 없는 계층: 대학생"), prepared.problems());
    }

    @Test
    void 소득에_자녀_가산이_있는데_자산에_자녀_칸이_없으면_문제로_남긴다() {
        // 3618 재현: 자산은 기본값 한 줄만 뽑고 자녀 1명·2명 이상 금액을 빠뜨린 경우
        var withChildGain = new NoticeExtraction.IncomeRule("S1", null, "VALUE",
                "도시근로자 가구원수별 가구당 월평균소득", 2025, new BigDecimal("100"), new BigDecimal("20"),
                new BigDecimal("10"), new BigDecimal("10"), new BigDecimal("20"), null, 0, "", "월평균소득의 100% 이하", 2);
        var noCar = new NoticeExtraction.Rule("CAR_VALUE_SELF_MAX", "S1", null, null, null, null, "VALUE",
                BigDecimal.ZERO, "원", "소유 불가", "청년 계층", 2);
        var extraction = new NoticeExtraction(null, List.of(segment("S1", "청년", "YOUTH")),
                List.of(asset("S1"), noCar), List.of(withChildGain));
        // 소득표에는 자녀 가산 금액이 있는 공고 (2인 자녀 1명 120%, 3인 자녀 2명 이상 120%)
        String source = SOURCE + NoticeExtractService.compact("7,039,524원 9,802,115원");

        var prepared = NoticeExtractService.prepare(extraction, source, IncomeTestTables.table());

        assertEquals(List.of("소득은 자녀 가산이 있는데 한도는 자녀 칸 없음: TOTAL_ASSETS_HOUSEHOLD_MAX seg=청년"),
                prepared.problems());
    }

    @Test
    void 한_계층에_같은_선택형_조건이_값만_다르면_문제로_남긴다() {
        // 3653 재현: 신혼부부 계층에 기혼과 예비신혼이 같이 들어가면 둘 다 충족해야 해서 아무도 통과 못 함
        var married = new NoticeExtraction.Rule("MARITAL_STATUS_EQ", "S1", null, null, null, null, "VALUE",
                null, null, "MARRIED", "청년 계층", 2);
        var engaged = new NoticeExtraction.Rule("MARITAL_STATUS_EQ", "S1", null, null, null, null, "VALUE",
                null, null, "ENGAGED", "청년 계층", 2);
        var extraction = new NoticeExtraction(null, List.of(segment("S1", "신혼부부", "NEWLYWED")),
                List.of(married, engaged), List.of(income("S1")));

        var prepared = NoticeExtractService.prepare(extraction, SOURCE, IncomeTestTables.table());

        assertEquals(1, prepared.problems().size());
        assertTrue(prepared.problems().get(0).startsWith("한 계층에 같은 조건이 값만 다르게 여러 줄: MARITAL_STATUS_EQ"));
    }

    @Test
    void 세대원_계층의_소득_규칙이_가구원수별이면_문제로_남긴다() {
        // 3653 재현: 청년 세대주와 세대원을 한 줄로 합쳐 세대원에게도 가구원 수별 금액이 들어간 경우
        var extraction = new NoticeExtraction(null,
                List.of(segment("S1", "청년(세대주)", "YOUTH"), segment("S2", "청년(세대원)", "YOUTH")),
                List.of(), List.of(income("S1,S2")));

        var prepared = NoticeExtractService.prepare(extraction, SOURCE, IncomeTestTables.table());

        assertEquals(List.of("세대원 계층인데 소득 규칙이 가구원 수별임: 청년(세대원)"), prepared.problems());
    }

    @Test
    void 혼인_기간이_년으로_적혀_있으면_개월로_바꿔_저장한다() {
        // 5493 실제 추출: "혼인기간 10년 이내"가 10으로 저장되면 판정은 10개월로 봄
        var years = new NoticeExtraction.Rule("MARRIAGE_DURATION_MONTHS_MAX", "신혼부부", null, null, null, null,
                "VALUE", new BigDecimal("10"), "년", null, "10년 이내", 3);
        var months = new NoticeExtraction.Rule("MARRIAGE_DURATION_MONTHS_MAX", "신혼부부", null, null, null, null,
                "VALUE", new BigDecimal("84"), "개월", null, "84개월 이내", 3);
        var age = new NoticeExtraction.Rule("AGE_MAX", null, null, null, null, null,
                "VALUE", new BigDecimal("39"), "세", null, "만 39세 이하", 3);

        assertEquals(new BigDecimal("120"), NoticeExtractService.toValueNum(years));
        assertEquals(new BigDecimal("84"), NoticeExtractService.toValueNum(months));
        assertEquals(new BigDecimal("39"), NoticeExtractService.toValueNum(age));
        assertEquals(new BigDecimal("251000000"), NoticeExtractService.toValueNum(asset(null)));
    }

    @Test
    void 계층이_없는_공고도_소득_규칙은_있어야_한다() {
        var extraction = new NoticeExtraction(null, List.of(), List.of(asset(null)), List.of());

        var prepared = NoticeExtractService.prepare(extraction, SOURCE, IncomeTestTables.table());

        assertEquals(List.of("소득 규칙이 한 줄도 없음"), prepared.problems());
    }

    @Test
    void 근거_문구가_원문에_없으면_통과하지_못한다() {
        var bad = new NoticeExtraction.IncomeRule(null, null, "NEEDS_REVIEW", "", null, null, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, 0, "기준 문구 없음", "원문에 없는 문구", 0);
        var extraction = new NoticeExtraction(null, List.of(), List.of(asset(null)), List.of(bad));

        var prepared = NoticeExtractService.prepare(extraction, SOURCE, IncomeTestTables.table());

        assertEquals(List.of("원문에 없는 문구"), prepared.notFound());
        assertFalse(prepared.passed());
    }

    @Test
    void 모델_답_json을_읽는다() {
        // rules에는 incomeBasis 칸이 없고, incomeRules의 가산은 숫자로 온다
        String json = """
                {"noticeDate":"2026-11-12",
                 "segments":[{"id":"S1","name":"청년","group":"YOUTH"}],
                 "rules":[{"fieldCode":"AGE_MAX","segment":"S1","rankNo":null,"householdSize":null,"childTier":null,
                           "valueState":"VALUE","number":39,"unit":"세","text":null,"quote":"만 39세 이하","quotePage":2}],
                 "incomeRules":[{"segment":"S1","rankNo":null,"valueState":"VALUE",
                           "incomeBasis":"도시근로자 가구원수별 가구당 월평균소득","baseYear":2025,"basePercent":100,
                           "householdGain1":20,"householdGain2":10,"childGain1":0,"childGain2":0,
                           "dualIncomeBasePercent":null,"fixedHouseholdSize":0,"note":"","quote":"100% 이하","quotePage":0}]}
                """;

        NoticeExtraction extraction = JsonMapper.builder().build().readValue(json, NoticeExtraction.class);

        assertEquals("S1", extraction.segments().get(0).id());
        assertNull(extraction.rules().get(0).incomeBasis());
        assertEquals(new BigDecimal("20"), extraction.incomeRules().get(0).householdGain1());
        // 신청 방법을 받기 전에 저장해 둔 답에는 신청 방법 칸이 없다. 그래도 읽히고 저장할 글자는 없음
        assertNull(NoticeExtractService.applyMethodText(extraction, SOURCE));
    }

    private static final String APPLY_SOURCE = NoticeExtractService.compact(
            "신청방법 인터넷(PC, 모바일앱) 신청을 원칙으로 하되, 고령자 등에 한하여 우편 신청 가능합니다.");

    private static NoticeExtraction withApply(List<String> methods, String quote) {
        return new NoticeExtraction(null, List.of(), List.of(), List.of(), methods, quote);
    }

    @Test
    void 신청_방법을_정해진_순서의_이름으로_바꾼다() {
        var extraction = withApply(List.of("MOBILE", "ONLINE"), "인터넷(PC, 모바일앱) 신청을 원칙으로");

        assertEquals("인터넷, 모바일", NoticeExtractService.applyMethodText(extraction, APPLY_SOURCE));
    }

    @Test
    void 신청_방법_근거_문구가_공고문에_없으면_저장하지_않는다() {
        var extraction = withApply(List.of("ONLINE", "VISIT"), "현장 방문 접수도 가능합니다");

        assertNull(NoticeExtractService.applyMethodText(extraction, APPLY_SOURCE));
    }

    @Test
    void 신청_방법이_공고문에_없으면_저장하지_않는다() {
        assertNull(NoticeExtractService.applyMethodText(withApply(List.of(), ""), APPLY_SOURCE));
        assertNull(NoticeExtractService.applyMethodText(withApply(null, null), APPLY_SOURCE));
    }

    @Test
    void 신청_방법_json을_읽고_답_형식에도_들어_있다() {
        String json = """
                {"noticeDate":null,"segments":[],"rules":[],"incomeRules":[],
                 "applyMethods":["ONLINE","MOBILE"],"applyMethodQuote":"인터넷(PC, 모바일앱) 신청을 원칙으로"}
                """;

        NoticeExtraction extraction = JsonMapper.builder().build().readValue(json, NoticeExtraction.class);

        assertEquals("인터넷, 모바일", NoticeExtractService.applyMethodText(extraction, APPLY_SOURCE));
        @SuppressWarnings("unchecked")
        var properties = (java.util.Map<String, Object>) NoticeExtractSchema.schema().get("properties");
        assertTrue(properties.containsKey("applyMethods"));
        assertTrue(properties.containsKey("applyMethodQuote"));
        // 구조화 출력은 null을 쓸 수 있는 칸을 16개까지만 받는다. 신청 방법을 넣어도 15개 그대로여야 함
        assertEquals(15, countNullable(NoticeExtractSchema.schema()));
    }

    private static NoticeExtraction.Rule childRule(String fieldCode, String segment, Integer rankNo, String number) {
        return new NoticeExtraction.Rule(fieldCode, segment, rankNo, null, null, null, "VALUE",
                new BigDecimal(number), fieldCode.startsWith("YOUNGEST") ? "세" : "명", null, "6세 이하 자녀", 3);
    }

    @Test
    void 자녀_나이_조건만_있으면_자녀_1명_이상_줄을_같이_만든다() {
        var rules = NoticeExtractService.addChildCount(List.of(
                childRule("YOUNGEST_CHILD_AGE_MAX", "한부모가족", null, "6"),
                childRule("YOUNGEST_CHILD_AGE_MAX", "신혼부부", 1, "6")));

        assertEquals(4, rules.size());
        var added = rules.get(2);
        assertEquals("MINOR_CHILD_COUNT_MIN", added.fieldCode());
        assertEquals("한부모가족", added.segment());
        assertEquals(0, BigDecimal.ONE.compareTo(added.number()));
        assertEquals("명", added.unit());
        assertEquals("6세 이하 자녀", added.quote()); // 근거 문구는 나이 조건의 것을 그대로 씀
        assertEquals(Integer.valueOf(1), rules.get(3).rankNo()); // 순위가 있으면 같은 순위로
    }

    @Test
    void 자녀_수_조건이_이미_있으면_더하지_않는다() {
        var rules = NoticeExtractService.addChildCount(List.of(
                childRule("YOUNGEST_CHILD_AGE_MAX", "다자녀", null, "18"),
                childRule("MINOR_CHILD_COUNT_MIN", "다자녀", null, "2")));

        assertEquals(2, rules.size());
    }

    @Test
    void 막내_자녀_나이_조건은_모집공고일_기준_출생일_조건으로_바꾼다() {
        var noticeDate = java.time.LocalDate.of(2026, 11, 19).atStartOfDay();
        var sixOrYounger = childRule("YOUNGEST_CHILD_AGE_MAX", "한부모가족", null, "6");
        // "2년 이내 출산"은 공고문 그대로 2, 년으로 받는다
        var bornWithinTwoYears = new NoticeExtraction.Rule("YOUNGEST_CHILD_AGE_MAX", "신생아 가구", 1, null, null, null,
                "VALUE", new BigDecimal("2"), "년", null, "2년 이내 출산한 자녀", 3);
        var count = childRule("MINOR_CHILD_COUNT_MIN", "한부모가족", null, "1");

        var rules = NoticeExtractService.childAgeToBirthDate(List.of(sixOrYounger, bornWithinTwoYears, count), noticeDate);

        // 공고문이 직접 적은 날짜와 같다: 6세 이하 = '19.11.20. 이후 출생, 2년 이내 출산 = '24.11.19. 이후 출생
        assertEquals("YOUNGEST_CHILD_BIRTH_DATE_MIN", rules.get(0).fieldCode());
        assertEquals("2019-11-20", rules.get(0).text());
        assertNull(rules.get(0).number());
        assertEquals("한부모가족", rules.get(0).segment());
        assertEquals("6세 이하 자녀", rules.get(0).quote());
        assertEquals("2024-11-19", rules.get(1).text());
        assertEquals(Integer.valueOf(1), rules.get(1).rankNo());
        assertEquals(count, rules.get(2)); // 자녀 수 조건은 그대로
    }

    @Test
    void 모집공고일을_모르면_막내_자녀_조건은_기타_조건으로_남긴다() {
        var rules = NoticeExtractService.childAgeToBirthDate(
                List.of(childRule("YOUNGEST_CHILD_AGE_MAX", null, null, "6")), null);

        assertEquals("OTHER", rules.get(0).fieldCode());
        assertEquals("막내 자녀 6세 이하", rules.get(0).text());
    }

    @Test
    void 순위를_가르는_거주_지역과_납입_횟수는_참고_사항으로_저장한다() {
        var region = new NoticeExtraction.Rule("RESIDENCE_REGION_EQ", null, 1, null, null, null, "VALUE",
                null, null, "부산광역시 기장군", "기장군 주민등록 주소지 거주", 4);
        var payment = new NoticeExtraction.Rule("SUBSCRIPTION_PAYMENT_COUNT_MIN", null, 2, null, null, null, "VALUE",
                new BigDecimal("6"), "회", null, "6회 이상 납입", 4);
        // 순위가 없는 거주 지역 조건은 신청 자격이므로 그대로 둔다
        var required = new NoticeExtraction.Rule("RESIDENCE_REGION_EQ", null, null, null, null, null, "VALUE",
                null, null, "충청북도", "충청북도 거주자만 신청 가능", 2);

        var rules = NoticeExtractService.rankOnlyToInfo(List.of(region, payment, required));

        assertEquals("INFO", rules.get(0).fieldCode());
        assertEquals("1순위: 부산광역시 기장군 거주", rules.get(0).text());
        assertNull(rules.get(0).rankNo()); // 순위 묶음의 충족 여부에 끼지 않게 순위 칸은 비움
        assertEquals("기장군 주민등록 주소지 거주", rules.get(0).quote());
        assertEquals("INFO", rules.get(1).fieldCode());
        assertEquals("2순위: 청약통장 6회 이상 납입", rules.get(1).text());
        assertEquals(required, rules.get(2));
    }

    private static NoticeExtraction.IncomeRule notStatedIncome(String segment) {
        return new NoticeExtraction.IncomeRule(segment, 1, "NOT_STATED", "", null, null, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, 0, "소득 기준 문구 없음", "청년 계층", 0);
    }

    private static NoticeExtraction.Rule status(String segment) {
        return new NoticeExtraction.Rule("OTHER", segment, null, null, null, null, "VALUE", null, null,
                "생계급여 수급자", "청년 계층", 2);
    }

    @Test
    void 소득_문구가_없고_신분_자격_줄이_있는_계층은_소득_줄을_만들지_않는다() {
        var extraction = new NoticeExtraction("2026-11-12",
                List.of(segment("S1", "가. 수급자", "RECIPIENT"), segment("S2", "나. 청년 계층", "YOUTH")),
                List.of(status("S1"), asset("S2")), List.of(notStatedIncome("S1"), income("S2")));

        var prepared = NoticeExtractService.prepare(extraction, SOURCE, IncomeTestTables.table());

        assertEquals(List.of(), prepared.problems()); // 소득 규칙은 받았으므로 '소득 규칙 없는 계층'으로 걸리지 않음
        assertTrue(prepared.incomeRows().stream().noneMatch(row -> "가. 수급자".equals(row.rule().segment())));
        assertEquals(8, prepared.incomeRows().size()); // 청년 계층 1인~8인만 남음
    }

    @Test
    void 소득_문구가_없어도_신분_자격_줄이_없는_계층은_확인_필요_줄로_남긴다() {
        var extraction = new NoticeExtraction("2026-11-12",
                List.of(segment("S1", "가. 수급자", "RECIPIENT"), segment("S2", "나. 철거민", "OTHER")),
                List.of(status("S1")), List.of(notStatedIncome("S1,S2")));

        var prepared = NoticeExtractService.prepare(extraction, SOURCE, IncomeTestTables.table());

        assertEquals(1, prepared.incomeRows().size());
        assertEquals("나. 철거민", prepared.incomeRows().get(0).rule().segment());
        assertEquals("NEEDS_REVIEW", prepared.incomeRows().get(0).rule().valueState());
    }

    @Test
    void 신분_자격_줄의_순위가_다르면_소득_줄을_확인_필요로_남긴다() {
        var otherRank = new NoticeExtraction.Rule("OTHER", "S1", 2, null, null, null, "VALUE", null, null,
                "생계급여 수급자", "청년 계층", 2); // 소득 규칙은 1순위, 신분 자격 줄은 2순위
        var extraction = new NoticeExtraction("2026-11-12", List.of(segment("S1", "가. 수급자", "RECIPIENT")),
                List.of(otherRank), List.of(notStatedIncome("S1")));

        var prepared = NoticeExtractService.prepare(extraction, SOURCE, IncomeTestTables.table());

        assertEquals(1, prepared.incomeRows().size());
        assertEquals("NEEDS_REVIEW", prepared.incomeRows().get(0).rule().valueState());
    }

    @Test
    void 공통_조건의_소득_문구_없음은_확인_필요_줄로_남긴다() {
        var extraction = new NoticeExtraction("2026-11-12", List.of(),
                List.of(status(null)), List.of(notStatedIncome(null)));

        var prepared = NoticeExtractService.prepare(extraction, SOURCE, IncomeTestTables.table());

        assertEquals(1, prepared.incomeRows().size());
        assertEquals("NEEDS_REVIEW", prepared.incomeRows().get(0).rule().valueState());
    }

    @Test
    void 추가_질문으로_받는_조건_코드가_답_형식에_있다() {
        @SuppressWarnings("unchecked")
        var properties = (java.util.Map<String, Object>) NoticeExtractSchema.schema().get("properties");
        String rules = String.valueOf(properties.get("rules"));
        for (String code : List.of("MINOR_CHILD_COUNT_MIN", "MINOR_CHILD_COUNT_MAX", "YOUNGEST_CHILD_AGE_MAX",
                "SUBSCRIPTION_PAYMENT_COUNT_MIN", "RESIDENCE_REGION_EQ", "INFO")) {
            assertTrue(rules.contains(code), code);
        }
        assertEquals(15, countNullable(NoticeExtractSchema.schema())); // 코드만 늘었고 null 칸은 그대로
    }

    // 답 형식 안에서 type이 ["글자", "null"]처럼 목록인 칸의 수
    private static int countNullable(Object node) {
        int count = 0;
        if (node instanceof java.util.Map<?, ?> map) {
            if (map.get("type") instanceof List<?>) count++;
            for (Object value : map.values()) count += countNullable(value);
        }
        return count;
    }
}
