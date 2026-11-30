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
}
