package com.example.zipfit.dto.input;

import com.example.zipfit.dto.input.FindAllBasicInputFieldResponseDto.ChoiceOption;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * 추가질문 조회 (13번) API 응답의 data 배열에 들어가는 질문 한 건이다.
 * ExtraQuestionService가 이 객체를 만들면 Spring이 응답을 보낼 때 JSON으로 바꾼다.
 * 단위나 선택지처럼 비어 있는 속성은 JSON에서 생략한다.
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ExtraQuestionResponse(
        String inputCode,                 // 답변을 보낼 때 어떤 질문의 답인지 식별하는 코드
        String label,                     // 입력 항목의 짧은 이름. 예를 들어 청약통장 납입 횟수
        String question,                  // 화면에 보여줄 문구. 예를 들어 청약통장에 몇 회 납입했나요?
        String inputType,                 // DATE, NUMBER, SELECT, MULTI 중 화면에 그릴 입력 형식
        List<ChoiceOption> choiceOptions, // 선택형에 표시할 값과 문구 목록
        String unit,                      // 숫자와 함께 표시할 단위. 예를 들어 회, 년
        String checkMethod,               // 값을 모를 때 확인하는 방법. 예를 들어 청약홈 -> 청약확인 -> 순위확인서
        String checkUrl                   // 확인할 수 있는 사이트 주소
) {
    // 확인 방법이 없는 질문을 만들 때 (테스트 등)
    public ExtraQuestionResponse(String inputCode, String label, String question,
                                 String inputType, List<ChoiceOption> choiceOptions, String unit) {
        this(inputCode, label, question, inputType, choiceOptions, unit, null, null);
    }
}
