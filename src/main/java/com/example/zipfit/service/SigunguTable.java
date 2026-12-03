package com.example.zipfit.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// 시·도마다 어떤 시·군·구가 있는지 적어 둔 표.
// 쓰는 곳: 순위 추출 답의 "시·도 + 시·군·구" 짝이 맞는지 검사, 회원이 적은 거주지 형식 확인.
// 시·도 이름은 ResidenceRegionMatcher가 맞춰 주는 짧은 이름(서울, 경기 등)을 쓴다.
// 표에 없는 이름은 틀렸다고 보지 않는다(새로 생긴 구 등). 다른 시·도에만 있는 이름일 때만 틀린 짝으로 본다.
final class SigunguTable {
    private static final Map<String, Set<String>> BY_SIDO = table();

    private SigunguTable() {
    }

    private static Map<String, Set<String>> table() {
        Map<String, Set<String>> table = new HashMap<>();
        put(table, "서울", "종로구 중구 용산구 성동구 광진구 동대문구 중랑구 성북구 강북구 도봉구 노원구 은평구 서대문구"
                + " 마포구 양천구 강서구 구로구 금천구 영등포구 동작구 관악구 서초구 강남구 송파구 강동구");
        put(table, "부산", "중구 서구 동구 영도구 부산진구 동래구 남구 북구 해운대구 사하구 금정구 강서구 연제구 수영구 사상구 기장군");
        put(table, "대구", "중구 동구 서구 남구 북구 수성구 달서구 달성군 군위군"); // 군위군은 2023년 경북에서 대구로 편입
        put(table, "인천", "중구 동구 미추홀구 연수구 남동구 부평구 계양구 서구 강화군 옹진군"
                + " 제물포구 영종구 검단구 서해구"); // 2026년 행정체제 개편으로 생긴 구 이름도 함께 둠
        put(table, "광주", "동구 서구 남구 북구 광산구");
        put(table, "대전", "동구 중구 서구 유성구 대덕구");
        put(table, "울산", "중구 남구 동구 북구 울주군");
        put(table, "세종", ""); // 시·군·구 없이 읍·면·동으로 바로 내려감
        put(table, "경기", "수원시 성남시 의정부시 안양시 부천시 광명시 평택시 동두천시 안산시 고양시 과천시 구리시 남양주시"
                + " 오산시 시흥시 군포시 의왕시 하남시 용인시 파주시 이천시 안성시 김포시 화성시 광주시 양주시 포천시 여주시"
                + " 연천군 가평군 양평군");
        put(table, "강원", "춘천시 원주시 강릉시 동해시 태백시 속초시 삼척시 홍천군 횡성군 영월군 평창군 정선군 철원군 화천군"
                + " 양구군 인제군 고성군 양양군");
        put(table, "충북", "청주시 충주시 제천시 보은군 옥천군 영동군 증평군 진천군 괴산군 음성군 단양군");
        put(table, "충남", "천안시 공주시 보령시 아산시 서산시 논산시 계룡시 당진시 금산군 부여군 서천군 청양군 홍성군 예산군 태안군");
        put(table, "전북", "전주시 군산시 익산시 정읍시 남원시 김제시 완주군 진안군 무주군 장수군 임실군 순창군 고창군 부안군");
        put(table, "전남", "목포시 여수시 순천시 나주시 광양시 담양군 곡성군 구례군 고흥군 보성군 화순군 장흥군 강진군 해남군"
                + " 영암군 무안군 함평군 영광군 장성군 완도군 진도군 신안군");
        put(table, "경북", "포항시 경주시 김천시 안동시 구미시 영주시 영천시 상주시 문경시 경산시 의성군 청송군 영양군 영덕군"
                + " 청도군 고령군 성주군 칠곡군 예천군 봉화군 울진군 울릉군");
        put(table, "경남", "창원시 진주시 통영시 사천시 김해시 밀양시 거제시 양산시 의령군 함안군 창녕군 고성군 남해군 하동군"
                + " 산청군 함양군 거창군 합천군");
        put(table, "제주", "제주시 서귀포시");
        return table;
    }

    private static void put(Map<String, Set<String>> table, String sido, String names) {
        table.put(sido, names.isBlank() ? Set.of() : Set.of(names.split(" ")));
    }

    // 이 시·도에 그 시·군·구가 있는지. 통합 시·도(전남광주)는 합쳐진 두 시·도 어느 쪽에 있어도 된다
    static boolean has(String sido, String sigungu) {
        for (String part : ResidenceRegionMatcher.partsOf(sido)) {
            if (BY_SIDO.getOrDefault(part, Set.of()).contains(sigungu)) {
                return true;
            }
        }
        return false;
    }

    // 이 시·도에 시·군·구가 하나라도 있는지 (세종은 없음)
    static boolean hasAny(String sido) {
        return ResidenceRegionMatcher.partsOf(sido).stream()
                .anyMatch(part -> !BY_SIDO.getOrDefault(part, Set.of()).isEmpty());
    }

    // 그 시·군·구 이름이 어느 시·도에든 있는지
    static boolean knows(String sigungu) {
        return BY_SIDO.values().stream().anyMatch(names -> names.contains(sigungu));
    }

    // 공백을 뗀 공고문 글자에 그 시·군·구 이름이 온전히 적혀 있는지.
    // "서구"가 "달서구" 안에만, "양주시"가 "남양주시" 안에만 있으면 없는 것으로 본다
    static boolean appearsIn(String compactSource, String sigungu) {
        List<String> longer = BY_SIDO.values().stream().flatMap(Set::stream)
                .filter(name -> name.length() > sigungu.length() && name.endsWith(sigungu))
                .distinct().toList();
        for (int at = compactSource.indexOf(sigungu); at >= 0; at = compactSource.indexOf(sigungu, at + 1)) {
            int end = at + sigungu.length();
            boolean insideLonger = longer.stream()
                    .anyMatch(name -> end >= name.length() && compactSource.startsWith(name, end - name.length()));
            if (!insideLonger) {
                return true;
            }
        }
        return false;
    }
}
