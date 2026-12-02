package com.example.zipfit.dto.lh;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** LH 상세 응답 dsSbd 한 줄: 단지 하나의 이름과 주소 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record LhComplexItem(
        @JsonProperty("LCC_NT_NM") String complexName,   // 단지명 (공급정보의 단지명과 같은 글자)
        @JsonProperty("LGDN_ADR") String address,        // 주소
        @JsonProperty("LGDN_DTL_ADR") String detail      // 상세 주소 (대부분 비어 있음)
) {
}
