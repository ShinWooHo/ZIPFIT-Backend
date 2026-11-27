package com.example.zipfit.service;

import java.util.List;
import java.util.Map;

// 소득 기준표: 도시근로자 가구원수별 가구당 월평균소득 100% (원)
// 공고문 표와 대조해 확인한 연도만 넣는다. 없는 연도의 공고는 확인 필요로 넘어간다.
final class IncomeBaseTable {
    static final int MAX_HOUSEHOLD = 8; // 표에 있는 가장 큰 가구원 수

    // 연도 -> 1인~8인 금액. 2025년 값은 공고 3618·3649·3653의 표와 대조함
    private static final Map<Integer, long[]> URBAN_WORKER = Map.of(
            2025, new long[]{3_813_363, 5_866_270, 8_168_429, 8_802_202,
                    9_326_985, 9_906_263, 10_485_541, 11_064_819}
    );

    private IncomeBaseTable() {
    }

    // 기준 이름이 도시근로자 월평균소득인지 (기준 중위소득 등은 표가 없어 계산하지 않음)
    static boolean isUrbanWorker(String incomeBasis) {
        return incomeBasis != null && incomeBasis.replaceAll("\\s+", "").contains("도시근로자");
    }

    static List<Integer> years() {
        return URBAN_WORKER.keySet().stream().sorted().toList();
    }

    static boolean hasYear(Integer year) {
        return year != null && URBAN_WORKER.containsKey(year);
    }

    // 그 연도, 그 가구원 수의 100% 금액
    static long base(int year, int householdSize) {
        return URBAN_WORKER.get(year)[householdSize - 1];
    }
}
