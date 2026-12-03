package com.example.zipfit.service;

import java.math.BigDecimal;
import java.util.List;

// 클로드가 공고문에서 뽑은 입주자 선정 순위 기준
public record NoticeRankExtraction(
        String selection, // RANKED(순위로 뽑음), FIRST_COME(선착순), NOT_STATED(순위 기준이 안 적힘)
        String selectionQuote, // 선정 방식 원문 근거. 없으면 빈 글자
        Integer selectionQuotePage, // 근거 쪽수. 없으면 0
        List<Rank> ranks, // 순위 기준 줄. 순위로 뽑지 않으면 빈 목록
        String priorNote, // ranks보다 먼저 적용되는 다른 순위 체계(입주자격완화 순위 등)를 풀어 쓴 문장. 없으면 빈 글자
        String priorQuote // 그 적용 순서가 적힌 원문 근거. 없으면 빈 글자
) {

    // 순위 체계가 하나뿐인 답
    public NoticeRankExtraction(String selection, String selectionQuote, Integer selectionQuotePage, List<Rank> ranks) {
        this(selection, selectionQuote, selectionQuotePage, ranks, "", "");
    }

    // 순위 기준 한 줄: 어느 단지·면적의 몇 순위가 어떤 기준인지
    public record Rank(
            String complex, // 단지 이름(보내 준 목록의 글자 그대로). 모든 단지에 같으면 ALL
            String segment, // 계층·공급 대상 이름(청년, 신혼부부 등). 모든 신청자에게 같으면 ALL
            BigDecimal areaFrom, // 전용면적 하한(이상). 없으면 0
            BigDecimal areaBelow, // 전용면적 상한(미만). 없으면 0
            Integer rankNo, // 순위
            String kind, // RESIDENCE, PLACE, SUBSCRIPTION, REST, OTHER
            List<String> regions, // 지역 이름("경기도 이천시"처럼 시·도부터). 지역 기준이 아니면 빈 목록
            Integer minCount, // 청약통장 최소 납입 횟수. 납입 기준이 아니면 0
            String text, // 기준을 풀어 쓴 문장
            String quote, // 원문 근거
            Integer quotePage // 근거 쪽수
    ) {
    }
}
