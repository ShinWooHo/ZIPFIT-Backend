package com.example.zipfit.dto.notice;

import java.math.BigDecimal;
import java.util.List;

/**
 * 내 순위 조회(POST /notices/{noticeId}/ranks) 응답.
 * 순위는 신청 자격이 아니라 당첨 우선순위다. 당첨 확률은 계산하지 않는다.
 */
public record NoticeRankResponseDto(
        Long noticeId,              // 공고 번호
        String selection,           // RANKED(순위로 뽑음), FIRST_COME(선착순), NOT_STATED(공고문에 기준 없음),
                                    // REVIEW(자동 확인 실패), NOT_EXTRACTED(아직 순위를 뽑지 않은 공고)
        String selectionText,       // 선정 방식을 풀어 쓴 문장
        String selectionQuote,      // 순위 없이 뽑는 공고(FIRST_COME)의 원문 근거. 없으면 null
        Integer selectionQuotePage, // 그 근거 쪽수
        List<Criterion> criteria,   // 공고문의 순위 기준. 공고문에 적힌 순서
        List<UnitRank> units        // 단지·주택형·계층별 내 순위. 단지나 면적으로 갈리지 않는 공고는 계층마다 한 줄
) {

    // 순위 기준 한 줄
    public record Criterion(
            String complexName,     // 단지명. null이면 모든 단지
            String segment,         // 계층·공급 대상(청년, 신혼부부 등). null이면 모든 신청자
            BigDecimal areaFrom,    // 전용면적 하한(㎡, 이상). null이면 하한 없음
            BigDecimal areaBelow,   // 전용면적 상한(㎡, 미만). null이면 상한 없음
            Integer rankNo,         // 순위
            String kind,            // RESIDENCE(거주 지역), PLACE(거주지 또는 대학·직장 소재지), SUBSCRIPTION(청약 납입 횟수), REST(그 밖 전부), OTHER(문장 기준)
            String regions,         // 거주 지역 목록(쉼표 구분)
            Integer minCount,       // 청약통장 최소 납입 횟수
            String text,            // 기준 문장
            String quote,           // 원문 근거
            Integer quotePage       // 근거 쪽수
    ) {
    }

    // 단지·주택형 하나에서의 내 순위
    public record UnitRank(
            String complexName,         // 단지명. 단지별 기준이 없는 공고는 null(공고 전체)
            String segment,             // 계층·공급 대상. 계층별 기준이 없는 공고는 null
            String houseType,           // 주택형. 공고 전체 줄은 null
            BigDecimal area,            // 주택형에서 읽은 전용면적(㎡). 못 읽으면 null
            Integer supplyCount,        // 공급 호수
            String location,            // 소재지
            String status,              // RANKED, NEEDS_INPUT, NEEDS_REVIEW, NOT_RANKED, NO_CRITERIA
            Integer rankNo,             // 내 순위. status가 RANKED일 때만
            List<String> missingInputs, // 입력이 필요한 항목 코드(RESIDENCE_REGION, SUBSCRIPTION_PAYMENT_COUNT)
            String reason               // 순위가 정해지지 않은 이유
    ) {
    }
}
