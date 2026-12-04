package com.example.zipfit.service;

import java.util.List;

// 신청현황 파일에서 모델이 읽어 온 답. 형식은 ApplyStatusPrompt.schema()와 같다
public record ApplyStatusExtraction(
        String announceDate,    // 모집공고일(YYYY-MM-DD). 모르면 빈 글자
        String stage,           // FINAL(접수 마감 뒤 최종), INTERIM(접수 도중), UNKNOWN
        String basis,           // 모집 인원 칸의 이름 그대로(예: 모집할 예비자수, 공급호수). 없으면 빈 글자
        List<Row> rows          // 단지·주택형별 숫자. 숫자가 없는 파일이면 빈 목록
) {
    public record Row(
            String complex,     // 단지명(파일에 적힌 그대로)
            String houseType,   // 주택형(파일에 적힌 그대로)
            String group,       // 공급 구분(1순위, 신혼부부 등)으로 나뉜 줄이면 그 이름. 아니면 빈 글자
            Integer recruit,    // 모집(공급) 인원·호수. 파일에 없으면 -1
            Integer applicants  // 신청자 수
    ) {
    }
}
