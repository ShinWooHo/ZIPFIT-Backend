package com.example.zipfit.dto.lh;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/*
lh 공급정보 응답
dsList01 한줄: 단지 주택형 하나
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record LhSupplyItem(
        @JsonProperty("SBD_LGO_NM")
        String complexName, // 단지명

        @JsonProperty("HTY_NNA")
        String houseType, // 주택형

        @JsonProperty("NOW_HSH_CNT")
        String supplyCount, // 이번 공급 세대수(글자로 받아서 저장할때 변환)

        @JsonProperty("LGDN_DTL_ADR")
        String location // 소재지
) {
}