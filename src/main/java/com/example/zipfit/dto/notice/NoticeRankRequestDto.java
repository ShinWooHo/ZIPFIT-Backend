package com.example.zipfit.dto.notice;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * 내 순위 조회(POST /notices/{noticeId}/ranks) 요청.
 * 두 값 모두 선택이다. 비워 보내면 순위 기준만 내려가고, 내 순위는 "입력 필요"로 나온다.
 * 거주지는 개인정보라 주소(쿼리)가 아니라 본문으로 받고, 저장하지 않는다.
 */
public record NoticeRankRequestDto(
        @Size(max = 100) String residence,               // 주민등록상 거주지. "경기도 이천시 갈산동"처럼 시·도부터
        @Min(0) @Max(1000) Integer subscriptionCount     // 청약통장 납입 횟수
) {
}
