package com.example.zipfit.constant;

import com.example.zipfit.dto.region.RegionOptionsResponseDto;
import com.example.zipfit.dto.region.RegionOptionsResponseDto.Group;
import com.example.zipfit.dto.region.RegionOptionsResponseDto.Option;
import java.util.List;


public final class RegionCatalog {

    private static final List<Area> METROPOLITAN_CITIES = List.of(
            new Area("서울", List.of("서울", "서울특별시", "서울시"), List.of()),
            new Area("부산", List.of("부산", "부산광역시", "부산시"), List.of()),
            new Area("대구", List.of("대구", "대구광역시", "대구시"), List.of()),
            new Area("인천", List.of("인천", "인천광역시", "인천시"), List.of()),
            new Area("광주", List.of("광주", "광주광역시"), List.of()),
            new Area("대전", List.of("대전", "대전광역시", "대전시"), List.of()),
            new Area("울산", List.of("울산", "울산광역시", "울산시"), List.of()),
            new Area("세종", List.of("세종", "세종특별자치시", "세종시"), List.of())
    );

    private static final List<Area> PROVINCES = List.of(
            new Area("경기", List.of("경기", "경기도"), List.of(
                    "고양시", "과천시", "광명시", "광주시", "구리시", "군포시", "김포시", "남양주시",
                    "동두천시", "부천시", "성남시", "수원시", "시흥시", "안산시", "안성시", "안양시",
                    "양주시", "여주시", "오산시", "용인시", "의왕시", "의정부시", "이천시", "파주시",
                    "평택시", "포천시", "하남시", "화성시")),
            new Area("강원", List.of("강원", "강원특별자치도", "강원도"), List.of(
                    "강릉시", "동해시", "삼척시", "속초시", "원주시", "춘천시", "태백시")),
            new Area("충북", List.of("충북", "충청북도"), List.of("제천시", "청주시", "충주시")),
            new Area("충남", List.of("충남", "충청남도"), List.of(
                    "계룡시", "공주시", "논산시", "당진시", "보령시", "서산시", "아산시", "천안시")),
            new Area("전북", List.of("전북", "전북특별자치도", "전라북도"), List.of(
                    "군산시", "김제시", "남원시", "익산시", "전주시", "정읍시")),
            new Area("전남", List.of("전남", "전라남도"), List.of(
                    "광양시", "나주시", "목포시", "순천시", "여수시")),
            new Area("경북", List.of("경북", "경상북도"), List.of(
                    "경산시", "경주시", "구미시", "김천시", "문경시", "상주시", "안동시", "영주시", "영천시", "포항시")),
            new Area("경남", List.of("경남", "경상남도"), List.of(
                    "거제시", "김해시", "밀양시", "사천시", "양산시", "진주시", "창원시", "통영시")),
            new Area("제주", List.of("제주", "제주특별자치도", "제주도"), List.of("서귀포시", "제주시"))
    );

    private RegionCatalog() {}

    public static RegionOptionsResponseDto options() {
        return new RegionOptionsResponseDto(List.of(
                new Group("특별시·광역시", toOptions(METROPOLITAN_CITIES)),
                new Group("도", toOptions(PROVINCES))
        ));
    }

    public static boolean matches(String selected, String... actualValues) {
        if (selected == null || selected.isBlank() || "ALL".equalsIgnoreCase(selected.strip())) {
            return true;
        }

        String normalizedSelection = normalize(selected);
        Area selectedArea = findArea(normalizedSelection);
        if (selectedArea != null) {
            return matchesArea(selectedArea, actualValues);
        }

        for (Area province : PROVINCES) {
            for (String city : province.children()) {
                if (normalize(city).equals(normalizedSelection)) {
                    return containsAny(actualValues, normalizedSelection);
                }
            }
        }
        return containsAny(actualValues, normalizedSelection);
    }

    public static String canonicalName(String selected) {
        if (selected == null || selected.isBlank()) {
            return null;
        }
        if ("ALL".equalsIgnoreCase(selected.strip())) {
            return "ALL";
        }
        String normalizedSelection = normalize(selected);
        Area area = findArea(normalizedSelection);
        if (area != null) {
            return area.name();
        }
        for (Area province : PROVINCES) {
            for (String city : province.children()) {
                if (normalize(city).equals(normalizedSelection)) {
                    return city;
                }
            }
        }
        return null;
    }

    // 주소 첫 단어(서울, 서울특별시 등)를 공고 지역 칸에 저장할 정식 이름으로 바꾼다. aliases의 두번째가 정식 이름(LH와 같은 이름)
    public static String officialName(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        Area area = findArea(normalize(value));
        return area == null ? null : area.aliases().get(1);
    }

    private static boolean matchesArea(Area area, String... actualValues) {
        for (String alias : area.aliases()) {
            String normalizedAlias = normalize(alias);
            for (String actual : actualValues) {
                String normalizedActual = normalize(actual);
                if (normalizedActual.isEmpty()) {
                    continue;
                }
                if (area.name().equals("광주") && alias.equals("광주")
                        && normalizedActual.contains("광주시")
                        && !normalizedActual.contains("광주광역시")) {
                    continue;
                }
                if (normalizedActual.contains(normalizedAlias)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Area findArea(String normalizedName) {
        return java.util.stream.Stream.concat(METROPOLITAN_CITIES.stream(), PROVINCES.stream())
                .filter(area -> area.aliases().stream().map(RegionCatalog::normalize)
                        .anyMatch(normalizedName::equals))
                .findFirst()
                .orElse(null);
    }

    private static boolean containsAny(String[] actualValues, String normalizedSelection) {
        for (String actual : actualValues) {
            if (normalize(actual).contains(normalizedSelection)) {
                return true;
            }
        }
        return false;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.replaceAll("[\\s·,，]", "");
    }

    private static List<Option> toOptions(List<Area> areas) {
        return areas.stream()
                .map(area -> new Option(area.name(), area.children()))
                .toList();
    }

    private record Area(String name, List<String> aliases, List<String> children) {}
}