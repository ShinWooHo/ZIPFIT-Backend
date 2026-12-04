package com.example.zipfit.service;

import com.example.zipfit.repository.NoticeRankRepository.RankRule;
import com.example.zipfit.service.NoticeRankCalculator.Result;
import com.example.zipfit.service.NoticeRankCalculator.Status;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class NoticeRankCalculatorTest { // 순위 기준과 회원 입력으로 단지·주택형별 내 순위 계산

    private static final BigDecimal FIFTY = BigDecimal.valueOf(50);

    // 국민임대 공고의 흔한 모양: 50㎡ 미만은 거주지, 50㎡ 이상은 청약 납입 횟수로 순위를 가름
    private static final List<RankRule> RULES = List.of(
            residence(null, null, FIFTY, 1, "경기도 이천시"),
            residence(null, null, FIFTY, 2, "경기도 용인시, 경기도 광주시, 경기도 여주시, 경기도 안성시"),
            rest(null, null, FIFTY, 3),
            subscription(null, FIFTY, null, 1, 24),
            subscription(null, FIFTY, null, 2, 6),
            rest(null, FIFTY, null, 3));

    private static RankRule residence(String complex, BigDecimal from, BigDecimal below, int rank, String regions) {
        return new RankRule(complex, null, from, below, rank, "RESIDENCE", regions, null, regions + " 거주", "q", 1);
    }

    private static RankRule subscription(String complex, BigDecimal from, BigDecimal below, int rank, int count) {
        return new RankRule(complex, null, from, below, rank, "SUBSCRIPTION", null, count, count + "회 이상 납입", "q", 1);
    }

    private static RankRule rest(String complex, BigDecimal from, BigDecimal below, int rank) {
        return new RankRule(complex, null, from, below, rank, "REST", null, null, "앞 순위가 아닌 사람", "q", 1);
    }

    @Test
    void 주택형_글자에서_전용면적을_읽는다() {
        assertThat(NoticeRankCalculator.areaOf("46")).isEqualByComparingTo("46");
        assertThat(NoticeRankCalculator.areaOf("26형")).isEqualByComparingTo("26");
        assertThat(NoticeRankCalculator.areaOf("26.85")).isEqualByComparingTo("26.85");
        assertThat(NoticeRankCalculator.areaOf("46(주거약자)")).isEqualByComparingTo("46");
        assertThat(NoticeRankCalculator.areaOf("39A-3")).isEqualByComparingTo("39");
        assertThat(NoticeRankCalculator.areaOf("16형(36.44㎡)")).isEqualByComparingTo("36.44"); // ㎡가 있으면 그 숫자
        assertThat(NoticeRankCalculator.areaOf("철거민")).isNull();
        assertThat(NoticeRankCalculator.areaOf(null)).isNull();
    }

    @Test
    void 오십_제곱미터_미만은_거주지로_순위가_갈린다() {
        assertThat(rank("46", "경기도 이천시 갈산동", null).rankNo()).isEqualTo(1);
        assertThat(rank("46", "경기도 여주시 가남읍", null).rankNo()).isEqualTo(2);
        assertThat(rank("46", "서울특별시 강동구", null).rankNo()).isEqualTo(3); // 그 밖은 3순위, 신청은 할 수 있음
    }

    @Test
    void 오십_제곱미터_이상은_청약_납입_횟수로_순위가_갈린다() {
        assertThat(rank("51", null, 24).rankNo()).isEqualTo(1);
        assertThat(rank("51", null, 23).rankNo()).isEqualTo(2);
        assertThat(rank("51", null, 5).rankNo()).isEqualTo(3);
        assertThat(rank("50", null, 6).rankNo()).isEqualTo(2); // 50㎡는 "이상" 쪽
    }

    @Test
    void 필요한_입력이_없으면_낮은_순위로_내리지_않고_입력을_요청한다() {
        Result small = rank("46", null, 30);
        assertThat(small.status()).isEqualTo(Status.NEEDS_INPUT);
        assertThat(small.missingInputs()).containsExactly(NoticeRankCalculator.RESIDENCE_INPUT);

        Result large = rank("59", "경기도 이천시", null);
        assertThat(large.status()).isEqualTo(Status.NEEDS_INPUT);
        assertThat(large.missingInputs()).containsExactly(NoticeRankCalculator.SUBSCRIPTION_INPUT);
    }

    @Test
    void 거주지를_시도만_적으면_가릴_수_없어_확인_필요다() {
        assertThat(rank("46", "경기도", null).status()).isEqualTo(Status.NEEDS_REVIEW);
    }

    @Test
    void 면적별_기준인데_주택형에서_면적을_못_읽으면_확인_필요다() {
        assertThat(rank("철거민", "경기도 이천시", 24).status()).isEqualTo(Status.NEEDS_REVIEW);
    }

    @Test
    void 단지마다_기준이_다르면_그_단지_기준만_쓴다() {
        List<RankRule> rules = List.of(
                residence("구미옥계", null, null, 1, "경상북도 구미시"),
                rest("구미옥계", null, null, 2),
                residence("김천혁신", null, null, 1, "경상북도 김천시"),
                rest("김천혁신", null, null, 2));

        assertThat(NoticeRankCalculator.rank(rules, "구미옥계", "26", "경상북도 구미시 옥계동", null).rankNo()).isEqualTo(1);
        assertThat(NoticeRankCalculator.rank(rules, "김천혁신", "26", "경상북도 구미시 옥계동", null).rankNo()).isEqualTo(2);
        assertThat(NoticeRankCalculator.rank(rules, "의성", "26", "경상북도 구미시", null).status())
                .isEqualTo(Status.NO_CRITERIA);
    }

    @Test
    void 문장으로만_적힌_기준은_자동으로_비교하지_않는다() {
        List<RankRule> rules = List.of(
                new RankRule(null, null, null, null, 1, "OTHER", null, null, "연접한 시·군에 거주", "q", 1),
                rest(null, null, null, 2));

        Result result = NoticeRankCalculator.rank(rules, "단지", "26", "경기도 이천시", 24);

        assertThat(result.status()).isEqualTo(Status.NEEDS_REVIEW); // 2순위로 내려 안내하지 않음
        assertThat(result.rankNo()).isNull();
    }

    @Test
    void 그_밖_순위가_없고_아무_순위에도_안_맞으면_해당_없음이다() {
        List<RankRule> rules = List.of(residence(null, null, null, 1, "경기도 이천시"));

        assertThat(NoticeRankCalculator.rank(rules, "단지", "26", "서울특별시 강동구", null).status())
                .isEqualTo(Status.NOT_RANKED);
    }

    @Test
    void 표시_줄만_있으면_순위_기준이_없는_것으로_본다() {
        List<RankRule> rules = List.of(
                new RankRule(null, null, null, null, null, "FIRST_COME", null, null, "선착순", null, null));

        assertThat(NoticeRankCalculator.rank(rules, "단지", "26", "경기도 이천시", 24).status())
                .isEqualTo(Status.NO_CRITERIA);
    }

    private static Result rank(String houseType, String residence, Integer subscriptionCount) {
        return NoticeRankCalculator.rank(RULES, "이천갈산3", houseType, residence, subscriptionCount);
    }

    // 행복주택의 흔한 모양: 계층마다 "거주지 또는 대학·직장 소재지"가 그 지역이면 1순위
    private static RankRule place(String segment, int rank, String regions) {
        return new RankRule(null, segment, null, null, rank, "PLACE", regions, null,
                regions + "이 거주지나 대학 소재지인 자", "q", 1);
    }

    @Test
    void 거주지나_대학_소재지로_인정하는_순위는_거주지가_맞으면_그_순위다() {
        List<RankRule> rules = List.of(place("대학생", 1, "서울특별시, 경기도 하남시"));

        Result seoul = NoticeRankCalculator.rank(rules, null, null, "서울특별시 마포구 성산동", null);
        assertThat(seoul.status()).isEqualTo(Status.RANKED);
        assertThat(seoul.rankNo()).isEqualTo(1);

        // 거주지는 아니어도 대학 소재지로 1순위일 수 있어서 "해당 순위 없음"으로 단정하지 않는다
        Result busan = NoticeRankCalculator.rank(rules, null, null, "부산광역시 수영구 광안동", null);
        assertThat(busan.status()).isEqualTo(Status.NEEDS_REVIEW);
        assertThat(busan.reason()).contains("대학·직장");

        Result noInput = NoticeRankCalculator.rank(rules, null, null, null, null);
        assertThat(noInput.status()).isEqualTo(Status.NEEDS_INPUT);
        assertThat(noInput.missingInputs()).containsExactly(NoticeRankCalculator.RESIDENCE_INPUT);
    }

    @Test
    void 거주지로는_아래_순위여도_대학_직장으로_윗순위가_될_수_있다고_알린다() {
        List<RankRule> rules = List.of(
                place("청년", 1, "경기도 수원시, 경기도 용인시"),
                place("청년", 2, "경기도, 서울특별시, 인천광역시"),
                new RankRule(null, "청년", null, null, 3, "REST", null, null, "1·2순위가 아닌 사람", "q", 1));

        Result suwon = NoticeRankCalculator.rank(rules, null, null, "경기도 수원시 팔달구 인계동", null);
        assertThat(suwon.rankNo()).isEqualTo(1);
        assertThat(suwon.reason()).isNull();

        Result seoul = NoticeRankCalculator.rank(rules, null, null, "서울특별시 마포구 성산동", null);
        assertThat(seoul.status()).isEqualTo(Status.RANKED);
        assertThat(seoul.rankNo()).isEqualTo(2);
        assertThat(seoul.reason()).contains("1순위가 될 수 있습니다");

        Result busan = NoticeRankCalculator.rank(rules, null, null, "부산광역시 수영구 광안동", null);
        assertThat(busan.rankNo()).isEqualTo(3);
        assertThat(busan.reason()).contains("1순위가 될 수 있습니다");
    }

    @Test
    void 신분으로_정하는_순위는_확인_필요로_남긴다() {
        // 매입·전세임대: 수급자, 한부모가족처럼 거주지나 납입 횟수로 가릴 수 없는 기준
        List<RankRule> rules = List.of(
                new RankRule(null, null, null, null, 1, "OTHER", null, null, "생계·의료급여 수급자", "q", 3),
                new RankRule(null, null, null, null, 2, "OTHER", null, null, "월평균소득 50% 이하", "q", 3));

        Result result = NoticeRankCalculator.rank(rules, null, null, "서울특별시 강동구 천호동", 24);
        assertThat(result.status()).isEqualTo(Status.NEEDS_REVIEW);
        assertThat(result.reason()).contains("1순위");
    }

    @Test
    void 윗순위_기준이_빠져_있으면_아래_순위로_확정하지_않는다() {
        // 추출에서 김천 단지의 1순위 줄이 빠진 경우: 김천 단지는 2순위(그 밖)만 남는다
        List<RankRule> rules = List.of(
                residence("구미옥계", null, null, 1, "경상북도 구미시"),
                rest(null, null, null, 2));

        Result gimcheon = NoticeRankCalculator.rank(rules, "김천혁신", "46", "경상북도 김천시 율곡동", null);
        assertThat(gimcheon.status()).isEqualTo(Status.NEEDS_REVIEW);
        assertThat(gimcheon.reason()).contains("1순위 기준을 찾지 못해");
        assertThat(NoticeRankCalculator.rank(rules, "구미옥계", "46", "서울특별시 강동구", null).rankNo()).isEqualTo(2);
    }

    @Test
    void 장소_기준도_거주지를_가릴_수_없으면_확인_필요다() {
        // 1순위 지역이 구까지 적혀 있는데 거주지는 시까지만 입력: 그 구에 살 수도 있으므로 2순위로 확정하지 않는다
        List<RankRule> rules = List.of(
                place("청년", 1, "경기도 수원시 영통구"),
                place("청년", 2, "경기도"),
                new RankRule(null, "청년", null, null, 3, "REST", null, null, "1·2순위가 아닌 사람", "q", 1));

        Result suwon = NoticeRankCalculator.rank(rules, null, null, "경기도 수원시", null);
        assertThat(suwon.status()).isEqualTo(Status.NEEDS_REVIEW);
    }
}
