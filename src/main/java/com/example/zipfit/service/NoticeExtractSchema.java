package com.example.zipfit.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// 클로드가 답할 json형식
// null을 쓸 수 있는 칸은 답 전체에서 16개까지만 허용된다(Claude 구조화 출력 제한). 지금 15개.
public class NoticeExtractSchema {
    // 조건 종류, 맞는게 없으면 OTHER. 소득(MONTHLY_INCOME_MAX)은 incomeRules로 따로 받음
    // EXCLUSION은 해당하는 사람만 신청이 막히는 제한 사유(외국인, 불법전대 이력 등). 갖춰야 하는 자격인 OTHER와 구분함
    // 자녀 수·막내 자녀 나이·청약통장 납입 횟수·거주 지역은 회원에게 추가 질문으로 받아 비교하는 조건
    // 막내 자녀 나이(YOUNGEST_CHILD_AGE_MAX)는 모델 답에만 쓰고, 저장할 때 출생일 조건(YOUNGEST_CHILD_BIRTH_DATE_MIN)으로 바꿈
    // INFO는 신청을 막지 않는 안내(완화·예외, 입주 전까지 갖추면 되는 것). 판정에서는 통과로 본다
    private static final List<String> FIELD_CODES = List.of(
            "AGE_MIN", "AGE_MAX",
            "HOUSEHOLD_SIZE_MIN", "HOUSEHOLD_SIZE_MAX",
            "TOTAL_ASSETS_SELF_MAX", "TOTAL_ASSETS_HOUSEHOLD_MAX",
            "CAR_VALUE_SELF_MAX", "CAR_VALUE_HOUSEHOLD_MAX",
            "HOMELESS_SELF_EQ", "HOMELESS_HOUSEHOLD_EQ",
            "OCCUPATION_GROUP_EQ", "MARITAL_STATUS_EQ",
            "MARRIAGE_DURATION_MONTHS_MAX",
            "MINOR_CHILD_COUNT_MIN", "MINOR_CHILD_COUNT_MAX", "YOUNGEST_CHILD_AGE_MAX",
            "SUBSCRIPTION_PAYMENT_COUNT_MIN", "RESIDENCE_REGION_EQ",
            "EXCLUSION", "INFO", "OTHER"
    );

    // 계층 성격
    static final List<String> SEGMENT_GROUPS = List.of(
            "STUDENT", "YOUTH", "NEWLYWED", "SINGLE_PARENT", "ELDERLY", "RECIPIENT", "OTHER"
    );

    // 신청 방법: 인터넷, 모바일, 방문, 우편
    static final List<String> APPLY_METHODS = List.of("ONLINE", "MOBILE", "VISIT", "MAIL");

//값이 없으면 null을 쓸 수 있는 칸
private static Map<String, Object> nullable(String type){
    return Map.of("type", List.of(type, "null"));
}

// 반드시 값을 써야 하는 칸
private static Map<String, Object> required(String type){
    return Map.of("type", type);
}

// 정해진 값 중 하나만 쓸 수 있는 칸
private static Map<String, Object> choice(List<String> values) {
    return Map.of("type", "string", "enum", values);
}

// 계층 한 줄에 들어갈 칸
private static Map<String, Object> segmentFields(){
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("id", required("string"));
    fields.put("name", required("string"));
    fields.put("group", choice(SEGMENT_GROUPS));
    return fields;
}

// 조건 한 줄에 들어갈 칸
private static Map<String, Object> ruleFields(){
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("fieldCode", choice(FIELD_CODES));
    fields.put("segment", nullable("string"));
    fields.put("rankNo", nullable("integer"));
    fields.put("householdSize", nullable("integer"));
    fields.put("childTier", nullable("integer"));
    fields.put("valueState", choice(List.of("VALUE", "NONE", "NOT_STATED")));
    fields.put("number", nullable("number"));
    fields.put("unit", nullable("string"));
    fields.put("text", nullable("string"));
    fields.put("quote", nullable("string"));
    fields.put("quotePage", nullable("integer"));
    return fields;
}

// 소득 규칙 한 줄에 들어갈 칸. null 칸 수 제한 때문에 가산·note·quotePage는 0이나 빈 글자로 받음
private static Map<String, Object> incomeRuleFields(){
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("segment", nullable("string"));
    fields.put("rankNo", nullable("integer"));
    fields.put("valueState", choice(List.of("VALUE", "NONE", "NOT_STATED", "NEEDS_REVIEW")));
    fields.put("incomeBasis", required("string"));
    fields.put("baseYear", nullable("integer"));
    fields.put("basePercent", nullable("number"));
    fields.put("householdGain1", required("number"));
    fields.put("householdGain2", required("number"));
    fields.put("childGain1", required("number"));
    fields.put("childGain2", required("number"));
    fields.put("dualIncomeBasePercent", nullable("number"));
    fields.put("fixedHouseholdSize", required("integer"));
    fields.put("note", required("string"));
    fields.put("quote", required("string"));
    fields.put("quotePage", required("integer"));
    return fields;
}

// 객체 칸: 모든 칸 필수, 정해진 칸 외ㅔㅇ는 못씀
private static Map<String, Object> object(Map<String, Object> fields){
    return Map.of("type", "object",
            "properties", fields,
            "required", List.copyOf(fields.keySet()),
            "additionalProperties", false
    );
}

private static Map<String, Object> array(Map<String, Object> fields){
    return Map.of("type", "array", "items", object(fields));
}

// 클로드한테 보낼 형식 전체
public static Map<String, Object> schema(){
    return schema(false);
}

public static Map<String, Object> schema(boolean includeShDetails){
    Map<String, Object> top = new LinkedHashMap<>();
    top.put("noticeDate", nullable("string"));
    top.put("segments", array(segmentFields()));
    top.put("rules", array(ruleFields()));
    top.put("incomeRules", array(incomeRuleFields()));
    // 신청 방법은 null 칸을 늘리지 않으려고 빈 목록·빈 글자로 받음
    top.put("applyMethods", Map.of("type", "array", "items", choice(APPLY_METHODS)));
    top.put("applyMethodQuote", required("string"));
    if (includeShDetails) {
        top.put("shDetails", object(Map.of(
                "schedules", array(Map.of("start", required("string"), "end", required("string"),
                        "quote", required("string"), "quotePage", required("integer"))),
                "supplies", array(Map.of("complexName", required("string"), "location", required("string"),
                        "houseType", required("string"), "supplyCount", required("integer"),
                        "quote", required("string"), "quotePage", required("integer")))
        )));
    }
    return object(top);
}
}
