package com.example.zipfit.dto.lh;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 LH 공고 목록 API 응답의 공고 한 줄 (dsList 안의 원소 하나).
 날짜는 형식이 섞여 있어서 일단 String으로 받고, 저장할 때 변환함.
 */

@JsonIgnoreProperties(ignoreUnknown = true)
public record LhNoticeItem(
        @JsonProperty("PAN_ID") String panId,

        @JsonProperty("UPP_AIS_TP_CD") String uppAisTpCd,

        @JsonProperty("AIS_TP_CD") String aisTpCd,

        @JsonProperty("SPL_INF_TP_CD") String splInfTpCd,

        @JsonProperty("CCR_CNNT_SYS_DS_CD") String ccrCnntSysDsCd,

        @JsonProperty("AIS_TP_CD_NM") String supplyType,

        @JsonProperty("PAN_NM") String title,

        @JsonProperty("CNP_CD_NM") String region,

        @JsonProperty("PAN_NT_ST_DT") String postDate,

        @JsonProperty("CLSG_DT") String closeDate,

        @JsonProperty("PAN_SS") String status,

        @JsonProperty("DTL_URL") String detailUrl,

        @JsonProperty("ALL_CNT") String allCount
) {
}