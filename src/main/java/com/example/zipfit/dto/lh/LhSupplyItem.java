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
        String location, // 소재지 (공급정보 응답에는 실제로 오지 않음. 주소는 상세 응답 dsSbd에서 채움)
        @JsonProperty("TOT_RSDC_SPL_QOM")
        String totalCount // 총공급물량. 전세임대는 세대수 대신 이 칸에 호수가 옴
) {
    // 총공급물량 없이 만들 때 (테스트)
    public LhSupplyItem(String complexName, String houseType, String supplyCount, String location) {
        this(complexName, houseType, supplyCount, location, null);
    }
}