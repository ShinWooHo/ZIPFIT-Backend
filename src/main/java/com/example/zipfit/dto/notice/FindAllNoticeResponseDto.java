package com.example.zipfit.dto.notice;

import com.example.zipfit.domain.Notice;

import java.time.LocalDateTime;

/**
 * 공고 목록(GET /notices)의 공고 카드 한 장.
 * 목록 화면에 필요한 값만 담고, 공급정보·첨부는 상세 API에서 내려준다.
 */
public record FindAllNoticeResponseDto(
        Long noticeId,                  // 상세 조회로 이동할 때 쓰는 공고 번호
        String title,                   // 공고명
        String supplyType,              // 공급 유형 (예: 국민임대)
        String region,                  // 지역
        String status,                  // 공고 상태 (예: 공고중, 접수마감)
        LocalDateTime postDate,         // 게시일
        LocalDateTime applyStartDate,   // 접수 시작일
        LocalDateTime applyEndDate      // 접수 마감일
) {
    // 엔티티를 응답 모양으로 바꾼다. 엔티티를 그대로 내보내지 않아 내부 칸(panId 등)이 밖으로 안 나간다.
    public static FindAllNoticeResponseDto from(Notice notice) {
        return new FindAllNoticeResponseDto(
                notice.getId(),
                notice.getTitle(),
                notice.getSupplyType(),
                notice.getRegion(),
                notice.getStatus(),
                notice.getPostDate(),
                notice.getApplyStartDate(),
                notice.getApplyEndDate()
        );
    }
}