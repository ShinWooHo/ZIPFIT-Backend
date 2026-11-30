package com.example.zipfit.service;

import java.util.ArrayList;
import java.util.List;

// 테스트용 소득 기준표. 실제로는 DB의 income_standard 표에서 읽는다 (값은 db/init의 초기 데이터와 같음)
final class IncomeTestTables {
    // 2025년 도시근로자 가구원수별 가구당 월평균소득 100%, 1인~8인
    static final long[] URBAN_2025 = {3_813_363, 5_866_270, 8_168_429, 8_802_202,
            9_326_985, 9_906_263, 10_485_541, 11_064_819};
    // 2026년 기준 중위소득 100%, 1인~8인
    static final long[] MEDIAN_2026 = {2_564_238, 4_199_292, 5_359_036, 6_494_738,
            7_556_719, 8_555_952, 9_515_150, 10_474_348};

    private IncomeTestTables() {
    }

    static IncomeBaseTable table() {
        List<IncomeBaseTable.Entry> entries = new ArrayList<>();
        entries.addAll(entries(2025, IncomeBaseTable.URBAN_WORKER, URBAN_2025));
        entries.addAll(entries(2026, IncomeBaseTable.MEDIAN, MEDIAN_2026));
        return new IncomeBaseTable(entries);
    }

    static List<IncomeBaseTable.Entry> entries(int year, String basis, long[] amounts) {
        List<IncomeBaseTable.Entry> entries = new ArrayList<>();
        for (int size = 1; size <= amounts.length; size++) {
            entries.add(new IncomeBaseTable.Entry(year, basis, size, amounts[size - 1]));
        }
        return entries;
    }
}
