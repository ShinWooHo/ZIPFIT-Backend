package com.example.zipfit.dto.lh;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** LH 상세 응답 dsAhflInfo 한 줄: 첨부파일 하나 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record LhFileItem(
        @JsonProperty("AHFL_URL") String url,                  // 다운로드 주소
        @JsonProperty("CMN_AHFL_NM") String fileName,          // 파일 이름
        @JsonProperty("SL_PAN_AHFL_DS_CD_NM") String fileRole  // 구분 (공고문(PDF) 등)
) {
}