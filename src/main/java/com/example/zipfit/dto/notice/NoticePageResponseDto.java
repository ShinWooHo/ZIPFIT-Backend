package com.example.zipfit.dto.notice;

import org.springframework.data.domain.Page;

import java.util.List;

/**
 * 공고 목록(GET /notices) 응답. 공고 카드 목록과 페이지 정보를 함께 담는다.
 */
public record NoticePageResponseDto(
        List<FindAllNoticeResponseDto> notices, // 이번 페이지의 공고 카드
        int page,                               // 현재 페이지 번호 (0부터 시작이지만 아래 함수에서 1로 변환)
        int size,                               // 한 페이지에 담는 개수
        long totalElements,                     // 조건에 맞는 전체 공고 수
        int totalPages                          // 전체 페이지 수
) {
    // Page를 그대로 내보내지 않고 프론트에 필요한 값만 꺼내 담는다.
    public static NoticePageResponseDto from(Page<FindAllNoticeResponseDto> page) {
        return new NoticePageResponseDto(
                page.getContent(),
                page.getNumber() + 1,// 0부터 세는거 1로 변환(프론트때문에)
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}