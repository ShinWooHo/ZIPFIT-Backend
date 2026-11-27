package com.example.zipfit.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// 클로드가 답할 json형식
// null을 쓸 수 있는 칸은 답 전체에서 16개까지만 허용된다(Claude 구조화 출력 제한). 지금 15개.
public class NoticeExtractSchema {
    // 조건 종류, 맞는게 없으면 OTHER. 소득(MONTHLY_INCOME_MAX)은 incomeRules로 따로 받음
    private static final List<String> FIELD_CODES = List.of(
            "AGE_MIN", "AGE_MAX",
            "HOUSEHOLD_SIZE_MIN", "HOUSEHOLD_SIZE_MAX",
            "TOTAL_ASSETS_SELF_MAX", "TOTAL_ASSETS_HOUSEHOLD_MAX",
            "CAR_VALUE_SELF_MAX", "CAR_VALUE_HOUSEHOLD_MAX",
            "HOMELESS_SELF_EQ", "HOMELESS_HOUSEHOLD_EQ",
            "OCCUPATION_GROUP_EQ", "MARITAL_STATUS_EQ",
            "MARRIAGE_DURATION_MONTHS_MAX", "OTHER"
    );

    // 계층 성격
    static final List<String> SEGMENT_GROUPS = List.of(
            "STUDENT", "YOUTH", "NEWLYWED", "SINGLE_PARENT", "ELDERLY", "RECIPIENT", "OTHER"
    );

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
    fields.put("valueState", choice(List.of("VALUE", "NONE", "NEEDS_REVIEW")));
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
    Map<String, Object> top = new LinkedHashMap<>();
    top.put("noticeDate", nullable("string"));
    top.put("segments", array(segmentFields()));
    top.put("rules", array(ruleFields()));
    top.put("incomeRules", array(incomeRuleFields()));
    return object(top);
}
}
