package com.example.zipfit.service;

import org.junit.jupiter.api.Test;

import static com.example.zipfit.constant.JudgmentStatus.*;
import static org.assertj.core.api.Assertions.assertThat;

class ResidenceRegionMatcherTest { // 공고의 거주 지역 조건과 회원이 입력한 거주지 비교

    private static final String SUYEONG_OR_HAEUNDAE = "부산광역시 수영구, 부산광역시 해운대구";

    @Test
    void 허용한_지역_중_한_곳에_살면_충족이다() {
        assertThat(ResidenceRegionMatcher.judge(SUYEONG_OR_HAEUNDAE, "부산광역시 수영구 광안동")).isEqualTo(ELIGIBLE);
        assertThat(ResidenceRegionMatcher.judge(SUYEONG_OR_HAEUNDAE, "부산광역시 해운대구")).isEqualTo(ELIGIBLE);
        assertThat(ResidenceRegionMatcher.judge(SUYEONG_OR_HAEUNDAE, "부산광역시 남구 대연동")).isEqualTo(INELIGIBLE);
        assertThat(ResidenceRegionMatcher.judge(SUYEONG_OR_HAEUNDAE, "서울특별시 강동구")).isEqualTo(INELIGIBLE);
    }

    @Test
    void 시도_이름은_줄여_적어도_같은_지역으로_본다() {
        assertThat(ResidenceRegionMatcher.judge(SUYEONG_OR_HAEUNDAE, "부산 수영구 광안동")).isEqualTo(ELIGIBLE);
        assertThat(ResidenceRegionMatcher.judge("충북", "충청북도 증평군 증평읍")).isEqualTo(ELIGIBLE);
    }

    @Test
    void 시도만_적힌_조건은_그_시도_전체가_해당한다() {
        assertThat(ResidenceRegionMatcher.judge("충청북도", "충청북도 증평군 증평읍")).isEqualTo(ELIGIBLE);
        assertThat(ResidenceRegionMatcher.judge("충청북도", "충청남도 천안시")).isEqualTo(INELIGIBLE);
    }

    @Test
    void 구_아래_시까지_적힌_조건도_비교한다() {
        assertThat(ResidenceRegionMatcher.judge("경기도 성남시", "경기도 성남시 분당구 정자동")).isEqualTo(ELIGIBLE);
        assertThat(ResidenceRegionMatcher.judge("경기도 성남시 분당구", "경기도 성남시 수정구")).isEqualTo(INELIGIBLE);
    }

    @Test
    void 가릴_수_없으면_확인_필요다() {
        // 회원이 시·군·구를 적지 않음
        assertThat(ResidenceRegionMatcher.judge(SUYEONG_OR_HAEUNDAE, "부산광역시")).isEqualTo(NEEDS_REVIEW);
        // 회원이 적은 시·도를 알아볼 수 없음
        assertThat(ResidenceRegionMatcher.judge(SUYEONG_OR_HAEUNDAE, "수영구 광안동")).isEqualTo(NEEDS_REVIEW);
        // 조건에 알아볼 수 없는 지역이 섞여 있고 다른 지역과도 맞지 않음
        assertThat(ResidenceRegionMatcher.judge("서울특별시 강동구, 연접지역", "경기도 하남시")).isEqualTo(NEEDS_REVIEW);
        assertThat(ResidenceRegionMatcher.judge("서울특별시 강동구, 연접지역", "서울특별시 강동구")).isEqualTo(ELIGIBLE);
        assertThat(ResidenceRegionMatcher.judge(" ", "서울특별시 강동구")).isEqualTo(NEEDS_REVIEW);
    }

    @Test
    void 통합_시도는_새_이름과_옛_이름을_서로_견준다() {
        String namgu = "전남광주통합특별시 남구";
        assertThat(ResidenceRegionMatcher.judge(namgu, "전남광주통합특별시 남구 효천동")).isEqualTo(ELIGIBLE);
        assertThat(ResidenceRegionMatcher.judge(namgu, "광주광역시 남구 효천동")).isEqualTo(ELIGIBLE);
        assertThat(ResidenceRegionMatcher.judge(namgu, "전라남도 나주시 빛가람동")).isEqualTo(INELIGIBLE);
        assertThat(ResidenceRegionMatcher.judge(namgu, "부산광역시 남구 대연동")).isEqualTo(INELIGIBLE);
        // 공고가 옛 이름, 회원이 새 이름
        assertThat(ResidenceRegionMatcher.judge("전라남도 영암군", "전남광주통합특별시 영암군 삼호읍")).isEqualTo(ELIGIBLE);
        // 통합 시·도 전체가 조건이면 광주든 전남이든 해당
        assertThat(ResidenceRegionMatcher.judge("전남광주통합특별시", "광주광역시 북구")).isEqualTo(ELIGIBLE);
        // 옛 시·도 전체가 조건이고 회원이 새 이름으로 적으면 시·군·구가 어느 쪽인지로 가린다
        assertThat(ResidenceRegionMatcher.judge("광주광역시", "전남광주통합특별시 북구 용봉동")).isEqualTo(ELIGIBLE);
        assertThat(ResidenceRegionMatcher.judge("광주광역시", "전남광주통합특별시 나주시")).isEqualTo(INELIGIBLE);
        assertThat(ResidenceRegionMatcher.judge("광주광역시", "전남광주통합특별시")).isEqualTo(NEEDS_REVIEW);
        // 합쳐지기 전 두 시·도끼리는 여전히 다른 지역
        assertThat(ResidenceRegionMatcher.judge("광주광역시", "전라남도 나주시")).isEqualTo(INELIGIBLE);
    }

    @Test
    void 거주지가_시도와_시군구_순서로_적혔는지_확인한다() {
        assertThat(ResidenceRegionMatcher.isComparable("경기도 이천시 갈산동")).isTrue();
        assertThat(ResidenceRegionMatcher.isComparable("경기 성남시 분당구")).isTrue();
        assertThat(ResidenceRegionMatcher.isComparable("세종특별자치시 한솔동")).isTrue(); // 시·군·구가 없는 시·도
        assertThat(ResidenceRegionMatcher.isComparable("전남광주통합특별시 광산구")).isTrue();
        assertThat(ResidenceRegionMatcher.isComparable("경기도 이천 갈산동")).isFalse(); // 시가 빠짐
        assertThat(ResidenceRegionMatcher.isComparable("경기도 이천시갈산동")).isFalse(); // 붙여 씀
        assertThat(ResidenceRegionMatcher.isComparable("이천시 갈산동")).isFalse(); // 시·도 없음
        assertThat(ResidenceRegionMatcher.isComparable("경기도")).isFalse(); // 시·군·구 없음
        assertThat(ResidenceRegionMatcher.isComparable("경상북도 군위군")).isFalse(); // 군위군은 대구
    }

    @Test
    void 이름이_겹치는_다른_구는_같은_지역으로_보지_않는다() {
        // "서구" 조건에 달서구 거주자, "양주시" 조건에 남양주시 거주자가 걸리면 안 된다
        assertThat(ResidenceRegionMatcher.judge("대구광역시 서구", "대구광역시 달서구 상인동")).isEqualTo(INELIGIBLE);
        assertThat(ResidenceRegionMatcher.judge("경기도 양주시", "경기도 남양주시 다산동")).isEqualTo(INELIGIBLE);
        assertThat(ResidenceRegionMatcher.judge("대구광역시 서구", "대구광역시 서구 내당동")).isEqualTo(ELIGIBLE);
    }
}
