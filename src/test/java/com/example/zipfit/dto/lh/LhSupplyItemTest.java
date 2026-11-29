package com.example.zipfit.dto.lh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;

class LhSupplyItemTest {

    @Test
    void 공급정보_소재지_필드를_읽는다() throws Exception {
        JsonMapper mapper = JsonMapper.builder().build();

        LhSupplyItem item = mapper.readValue(
                "{\"LGDN_DTL_ADR\":\"경기도 수원시 팔달구\"}", LhSupplyItem.class);

        assertEquals("경기도 수원시 팔달구", item.location());
    }
}