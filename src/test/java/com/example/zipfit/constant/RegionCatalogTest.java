package com.example.zipfit.constant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.Map;
import com.example.zipfit.dto.region.RegionOptionsResponseDto;
import org.junit.jupiter.api.Test;

class RegionCatalogTest {

    @Test
    void 특별시와_도별_시_선택지를_계층으로_반환한다() {
        RegionOptionsResponseDto options = RegionCatalog.options();

        assertEquals("특별시·광역시", options.groups().get(0).name());
        assertEquals(8, options.groups().get(0).regions().size());
        assertEquals("도", options.groups().get(1).name());
        assertEquals(9, options.groups().get(1).regions().size());
        assertTrue(options.groups().get(1).regions().stream()
                .filter(region -> region.name().equals("경기"))
                .anyMatch(region -> region.children().contains("부천시")));

        Map<String, Integer> expectedCityCounts = Map.of(
                "경기", 28, "강원", 7, "충북", 3, "충남", 8, "전북", 6,
                "전남", 5, "경북", 10, "경남", 8, "제주", 2);
        options.groups().get(1).regions().forEach(region ->
                assertEquals(expectedCityCounts.get(region.name()), region.children().size()));
    }
}