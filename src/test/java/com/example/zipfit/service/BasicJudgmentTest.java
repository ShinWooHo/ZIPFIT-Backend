package com.example.zipfit.service;

import com.example.zipfit.constant.JudgmentStatus;
import com.example.zipfit.domain.User;
import com.example.zipfit.domain.UserProfile;
import com.example.zipfit.repository.JudgmentRepository.NoticeSnapshot;
import com.example.zipfit.repository.JudgmentRepository.Rule;
import com.example.zipfit.repository.JudgmentRepository.RuleDisplay;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static com.example.zipfit.constant.JudgmentStatus.*;
import static com.example.zipfit.constant.NoticeExtractStatus.APPROVED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// 판정 규칙: 기본 정보로 다 맞으면 신청 가능, 추가 정보가 필요하면 확인 필요, 하나라도 안 맞으면 신청 불가
// LH 추출이 저장하는 '기준 없음' · 가구원 수별 소득 · 순위 줄을 이 규칙대로 판정하는지 확인한다 (DB 없이)
class BasicJudgmentTest {

    private final NoticeSnapshot notice = new NoticeSnapshot(1, "공고", null, APPROVED);
    private final User user = mock(User.class);
    private final UserProfile profile = mock(UserProfile.class);

    @Test
    void 기준_없음_줄은_비교에서_뺀다() {
        when(profile.getMonthlyIncome()).thenReturn(2_500_000L);
        var rules = List.of(simpleIncome(null, 3_000_000),
                new Rule(1, null, null, "CAR_VALUE_SELF_MAX", "CAR_VALUE",
                        null, "NONE", null, null, null, null, null, true)); // 자동차 기준 없음

        // 고르기 전에는 '기준 없음'이 확인 필요로 섞이고, 고른 뒤에는 빠져서 신청 가능이다.
        assertThat(BasicJudgment.evaluate(notice, rules, profile, user)).isEqualTo(NEEDS_REVIEW);
        assertThat(judge(rules, 1)).isEqualTo(ELIGIBLE);
    }

    @Test
    void 일인_가구는_본인_소득으로_바로_판정한다() {
        var rules = List.of(expanded(1, null, null, 3_000_000), expanded(2, null, null, 4_000_000));

        when(profile.getMonthlyIncome()).thenReturn(3_000_000L);
        assertThat(judge(rules, 1)).isEqualTo(ELIGIBLE);      // 1인 한도 300만 원 이하 (본인 소득 = 세대 소득)
        when(profile.getMonthlyIncome()).thenReturn(3_000_001L);
        assertThat(judge(rules, 1)).isEqualTo(INELIGIBLE);    // 1인 한도 초과
    }

    @Test
    void 이인_이상_가구는_본인_소득만으로_넘으면_불가_아니면_확인_필요다() {
        var rules = List.of(expanded(1, null, null, 3_000_000),
                expanded(2, null, null, 4_000_000),
                expanded(3, null, null, 5_000_000));

        when(profile.getMonthlyIncome()).thenReturn(3_500_000L);
        assertThat(judge(rules, 2)).isEqualTo(NEEDS_REVIEW);  // 2인 한도 안이지만 가족 소득을 더해 봐야 함
        when(profile.getMonthlyIncome()).thenReturn(4_000_001L);
        assertThat(judge(rules, 2)).isEqualTo(INELIGIBLE);    // 본인 소득만으로 2인 한도 초과
        when(profile.getMonthlyIncome()).thenReturn(5_500_000L);
        assertThat(judge(rules, 9)).isEqualTo(INELIGIBLE);    // 표보다 많은 가구원 수는 가장 큰 줄(3인 500만)로
    }

    @Test
    void 맞벌이_자녀_가산_한도_안이면_불가가_아니라_확인_필요다() {
        var rules = List.of(expanded(2, null, null, 4_000_000),       // 기본 줄 (맞벌이 아님 · 자녀 0)
                expanded(2, 1, null, 4_400_000),                        // 자녀 1명
                expanded(2, null, "DUAL_INCOME", 5_000_000));           // 맞벌이

        when(profile.getMonthlyIncome()).thenReturn(4_500_000L);
        assertThat(judge(rules, 2)).isEqualTo(NEEDS_REVIEW);  // 기본 한도는 넘었지만 맞벌이면 될 수 있음
        when(profile.getMonthlyIncome()).thenReturn(5_000_001L);
        assertThat(judge(rules, 2)).isEqualTo(INELIGIBLE);    // 어떤 줄로도 안 됨
    }

    @Test
    void 이인_이상_가구는_가구원_소득_합산_줄이_화면에_따로_보인다() {
        var display = new RuleDisplay("본인 월소득 상한", "원", "월평균소득 100% 이하", 3);
        var rules = List.of(new Rule(1, null, null, "MONTHLY_INCOME_MAX", "MONTHLY_INCOME",
                2, "VALUE", BigDecimal.valueOf(4_000_000), null, "도시근로자 월평균소득", null, null, true, display));

        var selected = BasicJudgment.selectRules(rules, 2);

        assertThat(selected).hasSize(2);
        assertThat(selected.get(0).amount()).isEqualByComparingTo("4000000");          // 본인 소득과 비교할 한도
        assertThat(selected.get(1).valueState()).isEqualTo("NEEDS_REVIEW");            // 가족 소득은 확인 필요
        assertThat(selected.get(1).display().label()).isEqualTo("가구원 소득 합산");
        assertThat(BasicJudgment.selectRules(rules, 1)).hasSize(1);                    // 1인 가구 표에는 따로 안 생김
    }

    @Test
    void 가구원_수를_모르면_소득은_확인_필요다() {
        when(profile.getMonthlyIncome()).thenReturn(1_000_000L);
        var rules = List.of(expanded(1, null, null, 3_000_000), expanded(2, null, null, 4_000_000));

        assertThat(judge(rules, null)).isEqualTo(NEEDS_REVIEW);
    }

    @Test
    void 순위는_하나만_충족하면_된다() {
        var rules = List.of(simpleIncome(1, 2_000_000), simpleIncome(2, 3_000_000)); // 1순위 · 2순위 소득 기준

        when(profile.getMonthlyIncome()).thenReturn(2_500_000L);
        assertThat(judge(rules, 1)).isEqualTo(ELIGIBLE);      // 2순위로 신청 가능
        when(profile.getMonthlyIncome()).thenReturn(3_500_000L);
        assertThat(judge(rules, 1)).isEqualTo(INELIGIBLE);    // 어느 순위도 안 됨
    }

    @Test
    void 가구원_수와_상관없는_소득_기준은_바로_비교한다() {
        // 세대원인 청년은 본인 소득만 1인 가구 기준으로 보는 줄 (소득 기준 이름은 있지만 가구원 수는 없음)
        var rule = new Rule(1, null, null, "MONTHLY_INCOME_MAX", "MONTHLY_INCOME",
                null, "VALUE", BigDecimal.valueOf(3_500_000), null, "도시근로자 월평균소득", null, null, true);

        when(profile.getMonthlyIncome()).thenReturn(3_000_000L);
        assertThat(judge(List.of(rule), 4)).isEqualTo(ELIGIBLE);
    }

    // selectRules로 고른 뒤 15번과 같은 방식으로 판정
    private JudgmentStatus judge(List<Rule> rules, Integer householdSize) {
        when(profile.getHouseholdSize()).thenReturn(householdSize);
        return BasicJudgment.evaluate(notice, BasicJudgment.selectRules(rules, householdSize), profile, user);
    }

    // 가구원 수 · 자녀 수 · 맞벌이로 펼쳐 저장된 소득 줄 (IncomeRuleExpander가 만드는 모양)
    private static Rule expanded(Integer householdSize, Integer childTier, String addonKind, long amount) {
        return new Rule(1, null, null, "MONTHLY_INCOME_MAX", "MONTHLY_INCOME",
                householdSize, "VALUE", BigDecimal.valueOf(amount), null, "도시근로자 월평균소득",
                addonKind, childTier, true);
    }

    // 한 줄짜리 소득 기준 (rank가 있으면 그 순위의 기준)
    private static Rule simpleIncome(Integer rank, long amount) {
        return new Rule(1, null, rank, "MONTHLY_INCOME_MAX", "MONTHLY_INCOME",
                null, "VALUE", BigDecimal.valueOf(amount), null, null, null, null, true);
    }
}