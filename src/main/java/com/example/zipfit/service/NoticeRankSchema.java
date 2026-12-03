package com.example.zipfit.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// 순위 추출에서 클로드가 답할 json 형식. 자격 조건 추출(NoticeExtractSchema)과 따로 부른다
public class NoticeRankSchema {
    public static final String ALL_COMPLEXES = "ALL"; // 모든 단지에 같은 기준
    static final List<String> SELECTIONS = List.of("RANKED", "FIRST_COME", "NOT_STATED");
    static final List<String> KINDS = List.of("RESIDENCE", "PLACE", "SUBSCRIPTION", "REST", "OTHER");
    public static final String ALL_SEGMENTS = "ALL"; // 모든 신청자에게 같은 기준
    public static final String PRIOR = "PRIOR"; // 표시 줄: 이 공고의 순위보다 먼저 적용되는 다른 순위 체계 안내

    private NoticeRankSchema() {
    }

    private static Map<String, Object> required(String type) {
        return Map.of("type", type);
    }

    private static Map<String, Object> choice(List<String> values) {
        return Map.of("type", "string", "enum", values);
    }

    // 객체 칸: 모든 칸 필수, 정해진 칸 외에는 못 씀
    private static Map<String, Object> object(Map<String, Object> fields) {
        return Map.of("type", "object",
                "properties", fields,
                "required", List.copyOf(fields.keySet()),
                "additionalProperties", false);
    }

    // complexNames: 이 공고의 단지 이름. 모델이 이 글자 그대로만 고르게 해서 공급정보와 바로 이어지게 함
    public static Map<String, Object> schema(List<String> complexNames) {
        List<String> complexes = new ArrayList<>(complexNames);
        complexes.add(ALL_COMPLEXES);

        Map<String, Object> rank = new LinkedHashMap<>();
        rank.put("complex", choice(complexes));
        rank.put("segment", required("string"));
        rank.put("areaFrom", required("number"));
        rank.put("areaBelow", required("number"));
        rank.put("rankNo", required("integer"));
        rank.put("kind", choice(KINDS));
        rank.put("regions", Map.of("type", "array", "items", required("string")));
        rank.put("minCount", required("integer"));
        rank.put("text", required("string"));
        rank.put("quote", required("string"));
        rank.put("quotePage", required("integer"));

        Map<String, Object> top = new LinkedHashMap<>();
        top.put("selection", choice(SELECTIONS));
        top.put("selectionQuote", required("string"));
        top.put("selectionQuotePage", required("integer"));
        top.put("ranks", Map.of("type", "array", "items", object(rank)));
        top.put("priorNote", required("string"));
        top.put("priorQuote", required("string"));
        return object(top);
    }
}
