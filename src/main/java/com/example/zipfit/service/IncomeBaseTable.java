package com.example.zipfit.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

// 소득 기준표: 기준 종류·연도·가구원 수별 100% 월소득 (원)
// 숫자는 코드에 두지 않고 DB의 income_standard 표에서 읽는다. 해마다 새 표가 고시되면 그 표에 줄만 추가하면 된다.
// 표에 없는 기준·연도의 공고는 금액을 계산하지 않고 확인 필요로 넘어간다.
public final class IncomeBaseTable {
    static final int MAX_HOUSEHOLD = 8; // 표에 있는 가장 큰 가구원 수

    public static final String URBAN_WORKER = "URBAN_WORKER"; // 도시근로자 가구원수별 가구당 월평균소득
    public static final String MEDIAN = "MEDIAN"; // 기준 중위소득

    // income_standard 표의 한 줄
    public record Entry(int year, String basis, int householdSize, long amount) {}

    // 기준 종류 -> 연도 -> 1인~8인 금액
    private final Map<String, Map<Integer, long[]>> tables = new HashMap<>();

    public IncomeBaseTable(List<Entry> entries) {
        Map<String, Map<Integer, long[]>> all = new HashMap<>();
        for (Entry entry : entries) {
            if (entry.basis() == null || entry.householdSize() < 1 || entry.householdSize() > MAX_HOUSEHOLD) {
                continue;
            }
            all.computeIfAbsent(entry.basis(), b -> new TreeMap<>())
                    .computeIfAbsent(entry.year(), y -> new long[MAX_HOUSEHOLD])[entry.householdSize() - 1] = entry.amount();
        }
        // 1인~8인이 다 있는 연도만 쓴다. 줄이 빠진 연도로 계산하면 0원이 나오기 때문
        all.forEach((basis, years) -> years.forEach((year, amounts) -> {
            if (java.util.Arrays.stream(amounts).allMatch(amount -> amount > 0)) {
                tables.computeIfAbsent(basis, b -> new TreeMap<>()).put(year, amounts);
            }
        }));
    }

    // 공고문의 기준 이름 -> 기준 종류. 표가 없는 기준(수급자 소득인정액 등)은 null
    static String basisCode(String incomeBasis) {
        if (incomeBasis == null) return null;
        String name = incomeBasis.replaceAll("\\s+", "");
        if (name.contains("중위소득")) return MEDIAN;
        if (name.contains("도시근로자")) return URBAN_WORKER;
        return null;
    }

    // 그 기준의 표가 있는 연도 (오래된 연도부터)
    List<Integer> years(String basis) {
        return List.copyOf(tables.getOrDefault(basis, Map.of()).keySet());
    }

    boolean hasYear(String basis, Integer year) {
        return year != null && tables.getOrDefault(basis, Map.of()).containsKey(year);
    }

    // 그 기준, 그 연도, 그 가구원 수의 100% 금액
    long base(String basis, int year, int householdSize) {
        return tables.get(basis).get(year)[householdSize - 1];
    }
}
