package com.example.zipfit.dto.notice;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 공고 신청현황 조회(GET /notices/{noticeId}/apply-status) 응답.
 * LH가 공지사항에 올린 신청(접수)현황 파일의 숫자다. 실시간 값이 아니고, LH가 글을 올리지 않은 공고는 posts가 비어 있다.
 */
public record NoticeApplyStatusResponseDto(
        Long noticeId,      // 공고 번호
        List<Post> posts    // 신청현황 글. 최근 글부터
) {

    // LH 공지사항 글 하나
    public record Post(
            String title,           // 글 제목
            LocalDate postedDate,   // 게시일
            String url,             // LH 글 주소
            String stage,           // FINAL(접수 마감 뒤 최종), INTERIM(접수 도중), UNKNOWN
            String basis,           // 모집 인원 칸의 이름(예: 모집할 예비자수). 없으면 null
            List<Row> rows          // 단지·주택형별 숫자
    ) {
    }

    public record Row(
            String complexName,     // 단지명(파일에 적힌 그대로)
            String houseType,       // 주택형(파일에 적힌 그대로)
            String groupName,       // 공급 구분(1순위, 신혼부부 등). 없으면 null
            Integer recruitCount,   // 모집 인원·호수. 파일에 없으면 null
            Integer applicantCount, // 신청자 수
            BigDecimal rate         // 신청자 수 ÷ 모집 인원(소수 둘째 자리). 모집 인원이 없거나 0이면 null
    ) {
    }
}
