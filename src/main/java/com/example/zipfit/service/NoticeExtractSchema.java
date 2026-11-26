package com.example.zipfit.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// 클로드가 답할 json형식
public class NoticeExtractSchema {
    // 조건 종류, 맞는게 없으면 OTHER
    private static final List<String> FIELD_CODES = List.of(
            "AGE_MIN", "AGE_MAX",
            "HOUSEHOLD_SIZE_MIN", "HOUSEHOLD_SIZE_MAX",
            "MONTHLY_INCOME_MAX",
            "TOTAL_ASSETS_SELF_MAX", "TOTAL_ASSETS_HOUSEHOLD_MAX",
            "CAR_VALUE_SELF_MAX", "CAR_VALUE_HOUSEHOLD_MAX",
            "HOMELESS_SELF_EQ", "HOMELESS_HOUSEHOLD_EQ",
            "OCCUPATION_GROUP_EQ", "MARITAL_STATUS_EQ",
            "MARRIAGE_DURATION_MONTHS_MAX", "OTHER"
    );

//값이 없으면 null을 쓸 수 있는 칸
private static Map<String, Object> nullable(String type){
    return Map.of("type", List.of(type, "null"));
}

// 정해진 값 중 하나만 쓸 수 있는 칸
private static Map<String, Object> choice(List<String> values) {
    return Map.of("type", "string", "enum", values);
}

// 조건 한 줄에 들어갈 칸
private static Map<String, Object> ruleFields(){
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("fieldCode", choice(FIELD_CODES));
    fields.put("segment", nullable("string"));
    fields.put("rankNo", nullable("integer"));
    fields.put("householdSize", nullable("integer"));
    fields.put("childTier", nullable("integer"));
    fields.put("incomeBasis", nullable("string"));
    fields.put("valueState", choice(List.of("VALUE", "NONE", "NOT_STATED")));
    fields.put("number", nullable("number"));
    fields.put("unit", nullable("string"));
    fields.put("text", nullable("string"));
    fields.put("quote", nullable("string"));
    fields.put("quotePage", nullable("integer"));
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

// 클로드한테 보낼 형식 전체
private static Map<String, Object> schema(){
    Map<String, Object> top = new LinkedHashMap<>();
    top.put("noticeDate", nullable("string"));
    top.put("rules", Map.of("type", "array", "items", object((ruleFields()))));
    return object(top);
}
}