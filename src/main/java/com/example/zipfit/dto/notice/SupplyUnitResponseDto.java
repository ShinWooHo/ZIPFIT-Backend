package com.example.zipfit.dto.notice;

import com.example.zipfit.domain.SupplyUnit;

/**
 * 공고 상세의 공급정보 한 줄 (단지 + 주택형 하나)
 */
public record SupplyUnitResponseDto(
        String complexName,   // 단지명
        String houseType,     // 주택형
        Integer supplyCount,  // 공급 호수
        String location       // 소재지
) {
    // 엔티티를 응답 모양으로 바꾼다
    public static SupplyUnitResponseDto from(SupplyUnit unit) {
        return new SupplyUnitResponseDto(
                unit.getComplexName(),
                unit.getHouseType(),
                unit.getSupplyCount(),
                unit.getLocation()
        );
    }
}