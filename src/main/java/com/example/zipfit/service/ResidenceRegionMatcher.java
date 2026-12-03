package com.example.zipfit.service;

import com.example.zipfit.constant.JudgmentStatus;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.example.zipfit.constant.JudgmentStatus.*;

// 공고의 거주 지역 조건과 회원이 입력한 거주지를 비교한다.
// 공고 조건: "부산광역시 수영구, 부산광역시 해운대구"처럼 쉼표로 이은 지역 이름 (그중 한 곳에 살면 충족)
// 회원 입력: "부산광역시 수영구 광안동"처럼 시·도, 시·군·구, 읍·면·동을 띄어 쓴 글자
final class ResidenceRegionMatcher {
    // 시·도 이름은 적는 방법이 여러 가지라 한 이름으로 맞춘다.
    // 목록에 없는 이름(새로 생긴 통합 시·도 등)은 비교하지 않고 확인 필요로 넘긴다.
    private static final Map<String, String> SIDO = sido();

    // 두 시·도가 합쳐진 통합 시·도. 공고문은 새 이름으로, 회원은 옛 이름으로 적을 수 있어 서로 견줄 수 있게 한다.
    // 광주의 구 이름과 전남의 시·군 이름은 겹치지 않아서 시·군·구까지 적혀 있으면 이름만으로 가릴 수 있다.
    private static final String MERGED_SIDO = "전남광주";
    private static final Set<String> MERGED_PARTS = Set.of("광주", "전남");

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
        put(names, MERGED_SIDO, "전남광주통합특별시");
        return names;
    }

    private static void put(Map<String, String> names, String canonical, String... aliases) {
        names.put(canonical, canonical);
        for (String alias : aliases) {
            names.put(alias, canonical);
        }
    }

    // 지역 이름이 알아볼 수 있는 시·도로 시작하는지 (순위 추출 결과를 저장하기 전에 검사)
    static boolean startsWithSido(String region) {
        List<String> words = words(region);
        return !words.isEmpty() && SIDO.containsKey(words.getFirst());
    }

    // 시·도 이름을 한 이름으로 맞춤(서울특별시 → 서울). 목록에 없으면 null
    static String sidoOf(String word) {
        return word == null ? null : SIDO.get(word);
    }

    // 그 시·도를 적는 이름 전부(서울 → 서울, 서울시, 서울특별시). 공고문에 그 시·도가 적혀 있는지 볼 때 쓴다
    static List<String> namesOf(String sido) {
        return SIDO.entrySet().stream().filter(entry -> entry.getValue().equals(sido)).map(Map.Entry::getKey).toList();
    }

    // 그 시·도를 이루는 시·도들. 통합 시·도만 둘이고 나머지는 자기 자신 하나
    static Set<String> partsOf(String sido) {
        return MERGED_SIDO.equals(sido) ? MERGED_PARTS : Set.of(sido);
    }

    // 회원이 적은 거주지를 순위 기준과 견줄 수 있는 형식인지: 아는 시·도로 시작하고, 그 시·도의 시·군·구가 이어져야 한다.
    // "경기도 이천 갈산동"(시 빠짐), "이천시 갈산동"(시·도 없음)처럼 적으면 엉뚱한 순위가 나와서 미리 거른다
    static boolean isComparable(String residence) {
        List<String> home = words(residence);
        if (home.isEmpty() || !SIDO.containsKey(home.getFirst())) {
            return false;
        }
        String sido = SIDO.get(home.getFirst());
        if (!SigunguTable.hasAny(sido)) {
            return true; // 세종처럼 시·군·구가 없는 시·도
        }
        return home.size() > 1 && SigunguTable.has(sido, home.get(1));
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
            String regionSido = SIDO.get(region.getFirst());
            List<String> detail = region.subList(1, region.size());
            if (!regionSido.equals(homeSido)) {
                // 한쪽은 통합 시·도 새 이름, 다른 쪽은 합쳐지기 전 이름일 때만 이어서 비교한다
                boolean ruleIsMerged = MERGED_SIDO.equals(regionSido) && MERGED_PARTS.contains(homeSido);
                boolean homeIsMerged = MERGED_SIDO.equals(homeSido) && MERGED_PARTS.contains(regionSido);
                if (!ruleIsMerged && !homeIsMerged) {
                    continue;
                }
                if (homeIsMerged && detail.isEmpty()) {
                    // 조건이 옛 시·도 전체(예: 광주광역시)인데 회원은 새 이름으로 적은 경우: 회원의 시·군·구가 어느 쪽인지 표로 가린다
                    if (!homeDetail.isEmpty() && SigunguTable.knows(homeDetail.getFirst())) {
                        if (SigunguTable.has(regionSido, homeDetail.getFirst())) {
                            return ELIGIBLE;
                        }
                    } else {
                        unclear = true; // 시·군·구를 안 적었거나 표에 없는 이름
                    }
                    continue;
                }
            }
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
