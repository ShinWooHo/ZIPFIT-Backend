package com.example.zipfit.dto.notice;

import com.example.zipfit.domain.Notice;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 공고 상세(GET /notices/{noticeId}) 응답.
 * 공고 정보 + 공급정보 목록 + 첨부파일 목록 + 정정공고 번호
 */
public record NoticeDetailResponseDto(
        Long noticeId,                        // 공고 번호
        String title,                         // 공고명
        String supplyType,                    // 공급 유형 (예: 국민임대)
        String region,                        // 지역
        String status,                        // 공고 상태
        LocalDateTime postDate,               // 게시일
        LocalDateTime closeDate,              // 공고 마감일
        LocalDateTime applyStartDate,         // 접수 시작일
        LocalDateTime applyEndDate,           // 접수 마감일 (날짜만. 시각은 00:00)
        LocalDateTime applyDeadline,          // 인터넷 접수 마감 일시(공고문에서 읽음). 못 읽었으면 null → 접수 마감일 그날 끝까지
        String applyMethod,                   // 신청 방식
        String detailUrl,                     // LH 공고 페이지 주소 (신청하러 가는 곳)
        Boolean isCorrection,                 // 이 공고가 정정공고인지
        Long correctedNoticeId,               // 이 공고를 정정한 공고 번호. 없으면 null
        List<SupplyUnitResponseDto> supplies, // 공급정보 목록
        List<NoticeFileResponseDto> files     // 첨부파일 목록
) {
    // 공고 엔티티와 따로 조회한 목록들을 합쳐 응답 모양으로 만든다
    public static NoticeDetailResponseDto of(Notice notice,
                                             Long correctedNoticeId,
                                             List<SupplyUnitResponseDto> supplies,
                                             List<NoticeFileResponseDto> files) {
        return new NoticeDetailResponseDto(
                notice.getId(),
                notice.getTitle(),
                notice.getSupplyType(),
                notice.getRegion(),
                notice.getStatus(),
                notice.getPostDate(),
                notice.getCloseDate(),
                notice.getApplyStartDate(),
                notice.getApplyEndDate(),
                notice.getApplyDeadline(),
                notice.getApplyMethod(),
                notice.getDetailUrl(),
                Boolean.TRUE.equals(notice.getIsCorrection()), // null이면 false
                correctedNoticeId,
                supplies,
                files
        );
    }
}