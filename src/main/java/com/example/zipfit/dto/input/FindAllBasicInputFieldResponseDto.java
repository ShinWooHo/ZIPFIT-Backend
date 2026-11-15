package com.example.zipfit.dto.input;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * 공통 ApiResponse의 data 배열에 들어가는 입력 항목 한 건.
 * 선택지나 하위 입력칸이 없으면 해당 속성은 응답 JSON에서 생략한다.
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record FindAllBasicInputFieldResponseDto(
        String inputCode,               // 화면과 서버가 같은 항목을 찾는 데 쓰는 코드
        String label,                   // 사용자에게 표시하는 항목 이름
        String inputType,               // DATE, NUMBER, SELECT, MULTI 중 표시할 입력 형식
        List<ChoiceOption> choiceOptions, // 단일 선택이나 복수 선택에 표시할 목록
        String unit,                    // 금액은 만원, 가구원 수는 명. 하위 입력칸도 같은 단위를 사용한다.
        List<SubField> subFields        // 자산과 차량 가액에 필요한 추가 입력칸
) {
    // value는 프로그램이 사용하는 선택 코드다. label은 같은 값을 화면에 표시할 때 사용한다.
    public record ChoiceOption(String value, String label) {}

    // key는 개별 입력칸을 식별한다. 예를 들어 totalAssetsSelf는 본인 명의 총자산을 가리킨다.
    public record SubField(String key, String label) {}
}
