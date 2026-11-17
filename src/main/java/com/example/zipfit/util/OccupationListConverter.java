package com.example.zipfit.util;

import com.example.zipfit.constant.Occupation;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import java.util.List;

/**
 * 학업·직업 계층 목록 <-> DB JSON 칸 (oppcupation_groups) 변환기
 * 예) [STUDENT, EARLY_CAREER] <->
 * ["STUDENT", "EARLY_CAREER"]
 * 엔티티 칸에 @Convert(converter = OccupationListConverter.class)를 붙여서 씀
 */
@Component
@Converter
@RequiredArgsConstructor
public class OccupationListConverter implements AttributeConverter<List<Occupation>, String> {

    /**
     * JSON을 읽을 때 "Occpuation 목록"으로 바꾸려고 알려 주는 값
     */
    private static final TypeReference<List<Occupation>> OCCUPATION_LIST = new TypeReference<>() {};

    /**
     * 스프링이 만들어 둔 JSON 도구 (LhApiClient에서 쓰는 것과 같은 것)
     */
    private final JsonMapper jsonMapper;

    /**
     * 목록 -> JSON 글자
     */
    @Override
    public String convertToDatabaseColumn(List<Occupation> occupations) {
        if (occupations == null) {
            return null;
        }

        return jsonMapper.writeValueAsString(occupations);
    }

    /**
     * JSON 글자 -> 목록
     */
    @Override
    public List<Occupation> convertToEntityAttribute(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }

        return jsonMapper.readValue(json, OCCUPATION_LIST);
    }
}
