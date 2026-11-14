package com.example.zipfit.dto.lh;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** LH 상세 응답 dsSplScdl 한 줄: 단지 하나의 접수 일정 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record LhScheduleItem(
        @JsonProperty("SBD_LGO_NM") String complexName,        // 단지명
        @JsonProperty("SBSC_ACP_ST_DT") String applyStart,     // 접수 시작일
        @JsonProperty("SBSC_ACP_CLSG_DT") String applyEnd      // 접수 마감일
) {
}