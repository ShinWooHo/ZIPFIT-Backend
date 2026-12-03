package com.example.zipfit.dto.notice;

/**
 * 지역별 공고 수(GET /notices/region-counts)의 한 줄.
 * region 값은 공고 목록(GET /notices)의 region 필터에 그대로 넣을 수 있다
 */
public record RegionCountResponseDto(
        String region,     // 지역 (예: 경기도, 인천광역시 외)
        Long openCount,    // 접수 중인 공고 수. 접수마감이 아니고 접수 마감일이 지나지 않은 공고 (목록이 기본으로 보여 주는 건수와 같다)
        Long totalCount    // 마감된 공고까지 합친 수. 목록에서 이 지역으로 걸렀을 때의 전체 건수와 같다
) {
}
