package com.example.zipfit.service;

import com.example.zipfit.constant.MaritalStatus;
import com.example.zipfit.domain.User;
import com.example.zipfit.domain.UserProfile;
import com.example.zipfit.dto.judgment.JudgmentSummary;
import com.example.zipfit.repository.JudgmentRepository;
import com.example.zipfit.repository.JudgmentRepository.NoticeSnapshot;
import com.example.zipfit.repository.JudgmentRepository.Rule;
import com.example.zipfit.repository.UserProfileRepository;
import com.example.zipfit.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static com.example.zipfit.constant.JudgmentStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class JudgmentServiceTest {
    private final JudgmentRepository judgments = mock(JudgmentRepository.class);
    private final UserProfileRepository profiles = mock(UserProfileRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final JudgmentService service = new JudgmentService(judgments, profiles, users);

    @Test
    void recalculatesFromCurrentBasicProfileOnEachRequest() {
        var profile = mock(UserProfile.class);
        when(users.findById(7L)).thenReturn(Optional.of(mock(User.class)));
        when(profiles.findById(7L)).thenReturn(Optional.of(profile));
        when(judgments.findNotices()).thenReturn(List.of(
                new NoticeSnapshot(2, "대기 중인 공고", null, "PENDING"),
                new NoticeSnapshot(1, "소득 상한 공고", null, "APPROVED")
        ));
        when(judgments.findRules()).thenReturn(List.of(incomeRule(1), incomeRule(2)));

        // 월소득이 상한과 같으면 허용한다. 대기 중인 공고는 규칙이 있어도 확인 필요다.
        when(profile.getMonthlyIncome()).thenReturn(250L);
        assertThat(service.findAll(7L)).containsExactly(
                new JudgmentSummary(2, "대기 중인 공고", NEEDS_REVIEW),
                new JudgmentSummary(1, "소득 상한 공고", ELIGIBLE)
        );

        // 동일한 공고를 다시 요청하면 변경된 기본 정보를 사용한다.
        when(profile.getMonthlyIncome()).thenReturn(251L);
        assertThat(service.findAll(7L)).containsExactly(
                new JudgmentSummary(2, "대기 중인 공고", NEEDS_REVIEW),
                new JudgmentSummary(1, "소득 상한 공고", INELIGIBLE)
        );

        // 월소득이 비어 있으면 확인 필요다.
        when(profile.getMonthlyIncome()).thenReturn(null);
        assertThat(service.findAll(7L).get(1).status()).isEqualTo(NEEDS_REVIEW);
    }

    @Test
    void leavesOutOfScopeRulesForDetailedJudgment() {
        var notice = new NoticeSnapshot(1, "공고", null, "APPROVED");
        var profile = mock(UserProfile.class);
        when(profile.getMonthlyIncome()).thenReturn(250L);
        var additionalRule = new Rule(1, null, null, "PAYMENT_COUNT_MIN", "PAYMENT_COUNT",
                null, "VALUE", BigDecimal.ONE, null, null, null, null, true);

        assertThat(BasicJudgment.evaluate(notice, List.of(incomeRule(1), additionalRule), profile, mock(User.class)))
                .isEqualTo(NEEDS_REVIEW);
    }

    @Test
    void evaluatesSignupMaritalInformationWithoutProfile() {
        var user = mock(User.class);
        var noticeDate = LocalDate.of(2026, 11, 19);
        when(users.findById(7L)).thenReturn(Optional.of(user));
        when(judgments.findNotices()).thenReturn(List.of(new NoticeSnapshot(1, "공고", noticeDate, "APPROVED")));
        var maritalRule = new Rule(1, null, null, "MARITAL_STATUS_EQ", null,
                null, "VALUE", null, "MARRIED", null, null, null, true);
        var durationRule = new Rule(1, null, null, "MARRIAGE_DURATION_MONTHS_MAX", null,
                null, "VALUE", BigDecimal.valueOf(84), null, null, null, null, true);
        when(judgments.findRules()).thenReturn(List.of(maritalRule, durationRule));

        when(user.getMaritalStatus()).thenReturn(MaritalStatus.MARRIED);
        assertThat(service.findAll(7L).getFirst().status()).isEqualTo(NEEDS_REVIEW);
        when(user.getMarriageDate()).thenReturn(noticeDate.minusMonths(84));
        assertThat(service.findAll(7L).getFirst().status()).isEqualTo(ELIGIBLE);
        when(user.getMarriageDate()).thenReturn(noticeDate.minusMonths(84).minusDays(1));
        assertThat(service.findAll(7L).getFirst().status()).isEqualTo(INELIGIBLE);
        when(user.getMarriageDate()).thenReturn(noticeDate.minusMonths(84));
        when(user.getMaritalStatus()).thenReturn(MaritalStatus.ENGAGED);
        when(judgments.findRules()).thenReturn(List.of(maritalRule));
        assertThat(service.findAll(7L).getFirst().status()).isEqualTo(INELIGIBLE);
    }

    private Rule incomeRule(long noticeId) {
        return new Rule(noticeId, null, null, "MONTHLY_INCOME_MAX", "MONTHLY_INCOME",
                null, "VALUE", new BigDecimal("250.00"), null, null, null, null, true);
    }
}
