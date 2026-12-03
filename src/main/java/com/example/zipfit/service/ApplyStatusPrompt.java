package com.example.zipfit.service;

import java.util.List;
import java.util.Map;

// 신청현황 파일(pdf)에서 단지·주택형별 모집 인원과 신청자 수를 뽑는 질문과 답 형식
final class ApplyStatusPrompt {
    static final List<String> STAGES = List.of("FINAL", "INTERIM", "UNKNOWN");

    private ApplyStatusPrompt() {
    }

    // postTitle: LH 공지사항 글 제목. 파일에 공고일이나 단지명이 없을 때 참고하라고 같이 준다
    static String prompt(String postTitle) {
        return """
                첨부한 파일은 LH가 공지사항에 올린 임대주택 신청(접수)현황입니다.
                단지·주택형별 모집 인원과 신청자 수를 표에 적힌 그대로 옮겨 주세요. 계산하거나 추정하지 않습니다.

                - announceDate: 이 모집의 입주자모집공고일을 YYYY-MM-DD로 적습니다. 파일에 없으면 아래 글 제목에서 찾고,
                  둘 다 없으면 빈 글자로 둡니다. 접수일이나 게시일을 공고일로 적지 않습니다.
                - stage: 접수가 끝난 뒤의 최종 현황이면 FINAL, 접수 도중의 현황(1순위만 마감, 며칠 차 현황 등)이면 INTERIM,
                  알 수 없으면 UNKNOWN.
                - basis: 모집 인원 칸의 이름을 그대로 적습니다(예: "모집할 예비자수", "공급호수", "공급(예비자)"). 없으면 빈 글자.
                - rows: 단지·주택형마다 한 줄.
                  complex: 단지명을 파일에 적힌 그대로. 표에 단지명이 없고 글 제목이나 파일 머리말에 단지가 하나만 나오면 그 이름.
                  houseType: 주택형을 적힌 그대로(예: "36㎡", "16A", "59형").
                  group: 같은 주택형이 순위나 공급 구분(1순위, 신혼부부, 주거약자 등)으로 나뉘어 있고 구분마다 모집 인원이
                         따로 적혀 있을 때만 그 구분 이름. 아니면 빈 글자.
                  recruit: 모집 인원 또는 공급 호수. 파일에 없으면 -1.
                  applicants: 신청자 수(여러 접수 방법이 나뉘어 있으면 합계 칸의 값).
                - 합계·총계 줄, 모집 인원 없이 신청 유형별로만 쪼갠 세부 숫자, 당첨자·서류제출대상자 명단은 넣지 않습니다.
                - 신청 숫자가 없는 파일(마감 안내문, 명단 등)이면 rows를 빈 목록으로 둡니다.

                [글 제목]
                %s
                """.formatted(postTitle == null ? "" : postTitle);
    }

    static Map<String, Object> schema() {
        Map<String, Object> row = Map.of(
                "type", "object",
                "properties", Map.of(
                        "complex", Map.of("type", "string"),
                        "houseType", Map.of("type", "string"),
                        "group", Map.of("type", "string"),
                        "recruit", Map.of("type", "integer"),
                        "applicants", Map.of("type", "integer")),
                "required", List.of("complex", "houseType", "group", "recruit", "applicants"),
                "additionalProperties", false);
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "announceDate", Map.of("type", "string"),
                        "stage", Map.of("type", "string", "enum", STAGES),
                        "basis", Map.of("type", "string"),
                        "rows", Map.of("type", "array", "items", row)),
                "required", List.of("announceDate", "stage", "basis", "rows"),
                "additionalProperties", false);
    }
}
