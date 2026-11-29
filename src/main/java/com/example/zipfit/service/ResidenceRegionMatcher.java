package com.example.zipfit.service;

import com.example.zipfit.constant.JudgmentStatus;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.example.zipfit.constant.JudgmentStatus.*;

// 공고의 거주 지역 조건과 회원이 입력한 거주지를 비교한다.
// 공고 조건: "부산광역시 수영구, 부산광역시 해운대구"처럼 쉼표로 이은 지역 이름 (그중 한 곳에 살면 충족)
// 회원 입력: "부산광역시 수영구 광안동"처럼 시·도, 시·군·구, 읍·면·동을 띄어 쓴 글자
final class ResidenceRegionMatcher {
    // 시·도 이름은 적는 방법이 여러 가지라 한 이름으로 맞춘다.
    // 목록에 없는 이름(새로 생긴 통합 시·도 등)은 비교하지 않고 확인 필요로 넘긴다.
    private static final Map<String, String> SIDO = sido();

    private ResidenceRegionMatcher() {
    }

    private static Map<String, String> sido() {
        Map<String, String> names = new HashMap<>();
        put(names, "서울", "서울시", "서울특별시");
        put(names, "부산", "부산시", "부산광역시");
        put(names, "대구", "대구시", "대구광역시");
        put(names, "인천", "인천시", "인천광역시");
        put(names, "광주", "광주광역시"); // "광주시"는 경기도 광주시와 겹쳐 넣지 않음
        put(names, "대전", "대전시", "대전광역시");
        put(names, "울산", "울산시", "울산광역시");
        put(names, "세종", "세종시", "세종특별자치시");
        put(names, "경기", "경기도");
        put(names, "강원", "강원도", "강원특별자치도");
        put(names, "충북", "충청북도");
        put(names, "충남", "충청남도");
        put(names, "전북", "전라북도", "전북특별자치도");
        put(names, "전남", "전라남도");
        put(names, "경북", "경상북도");
        put(names, "경남", "경상남도");
        put(names, "제주", "제주도", "제주특별자치도");
        return names;
    }

    private static void put(Map<String, String> names, String canonical, String... aliases) {
        names.put(canonical, canonical);
        for (String alias : aliases) {
            names.put(alias, canonical);
        }
    }

    // ruleRegions: 공고 조건의 지역 목록, residence: 회원이 입력한 거주지
    static JudgmentStatus judge(String ruleRegions, String residence) {
        List<String> home = words(residence);
        if (ruleRegions == null || ruleRegions.isBlank() || home.isEmpty() || !SIDO.containsKey(home.getFirst())) {
            return NEEDS_REVIEW; // 시·도를 알아볼 수 없으면 비교하지 않는다.
        }
        String homeSido = SIDO.get(home.getFirst());
        List<String> homeDetail = home.subList(1, home.size());

        boolean unclear = false; // 비교할 수 없는 지역이 조건에 섞여 있는지
        for (String candidate : ruleRegions.split(",")) {
            List<String> region = words(candidate);
            if (region.isEmpty()) {
                continue;
            }
            if (!SIDO.containsKey(region.getFirst())) {
                unclear = true; // 시·도 없이 적힌 지역이나 "연접지역" 같은 말
                continue;
            }
            if (!SIDO.get(region.getFirst()).equals(homeSido)) {
                continue;
            }
            List<String> detail = region.subList(1, region.size());
            if (homeDetail.containsAll(detail)) {
                return ELIGIBLE; // 시·도만 적힌 조건이면 그 시·도 전체가 해당
            }
            if (homeDetail.size() < detail.size()) {
                unclear = true; // 회원이 시·군·구까지 적지 않아 가릴 수 없음
            }
        }
        return unclear ? NEEDS_REVIEW : INELIGIBLE;
    }

    private static List<String> words(String text) {
        if (text == null) {
            return List.of();
        }
        return Arrays.stream(text.strip().split("\\s+")).filter(word -> !word.isEmpty()).toList();
    }
}
