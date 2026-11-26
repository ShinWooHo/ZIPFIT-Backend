package com.example.zipfit.service;

import com.example.zipfit.constant.MaritalStatus;
import com.example.zipfit.constant.NoticeExtractStatus;
import com.example.zipfit.domain.User;
import com.example.zipfit.domain.UserProfile;
import com.example.zipfit.dto.input.ExtraQuestionResponse;
import com.example.zipfit.dto.judgment.FinalJudgmentResponse.Condition;
import com.example.zipfit.dto.judgment.FinalJudgmentResponse.ReviewReason;
import com.example.zipfit.dto.judgment.JudgmentSummary;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.JudgmentRepository;
import com.example.zipfit.repository.JudgmentRepository.NoticeSnapshot;
import com.example.zipfit.repository.JudgmentRepository.Rule;
import com.example.zipfit.repository.JudgmentRepository.RuleDisplay;
import com.example.zipfit.repository.UserProfileRepository;
import com.example.zipfit.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.example.zipfit.constant.JudgmentStatus.*;
import static com.example.zipfit.constant.NoticeExtractStatus.APPROVED;
import static com.example.zipfit.constant.NoticeExtractStatus.PENDING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class JudgmentServiceTest {
    private final JudgmentRepository judgments = mock(JudgmentRepository.class);
    private final UserProfileRepository profiles = mock(UserProfileRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ExtraQuestionService questions = mock(ExtraQuestionService.class);
    private final JudgmentService service = new JudgmentService(judgments, profiles, users, questions);

    @Test
    void evaluatesBasicIncomeAndAdditionalPaymentsTogether() {
        // 같은 공고에 기본 소득 상한과 추가 질문인 청약통장 납입 하한을 함께 둔다.
        when(users.findById(7L)).thenReturn(Optional.of(mock(User.class)));
        when(judgments.findNotice(1L)).thenReturn(Optional.of(new NoticeSnapshot(1, "공고", null, APPROVED)));
        when(questions.findByNoticeId(1L)).thenReturn(List.of(
                new ExtraQuestionResponse("PAYMENT_COUNT", "납입 횟수", "몇 회 납입했나요?", "NUMBER", List.of(), "회")));
        var paymentRule = new Rule(1, null, null, "PAYMENT_COUNT_MIN", "PAYMENT_COUNT",
                null, "VALUE", BigDecimal.valueOf(6), null, null, null, null, true,
                new RuleDisplay("청약통장 납입 횟수", "회", "청약저축에 6회 이상 납입한 자", 4));
        when(judgments.findRules(1L)).thenReturn(List.of(incomeRule(1), paymentRule));
        var profile = mock(UserProfile.class);
        when(profiles.findById(7L)).thenReturn(Optional.of(profile));
        when(profile.getMonthlyIncome()).thenReturn(2_500_000L);

        // 답변이 없으면 추가 질문이 필요하고, 기준과 같으면 충족하며, 기준 아래면 불충족이다.
        var pending = service.judgeNotice(7L, 1L, Map.of());
        assertThat(pending.reviewReason()).isEqualTo(ReviewReason.ADDITIONAL_ANSWERS_REQUIRED);
        // 미입력을 충족으로 가정한 재평가는 응답의 조건별 실제 결과에 섞이지 않는다.
        assertThat(pending.conditions()).hasSize(2);
        assertThat(pending.conditions().getLast().status()).isEqualTo(NEEDS_REVIEW);
        var missingEvidence = service.collectEvidence(7L, 1L, Map.of());
        assertThat(missingEvidence.judgment().status()).isEqualTo(pending.status());
        assertThat(missingEvidence.judgment().reviewReason()).isEqualTo(pending.reviewReason());
        assertThat(missingEvidence.judgment().conditions()).isNull();
        assertThat(missingEvidence.conditions()).anySatisfy(condition -> {
            assertThat(condition.fieldCode()).isEqualTo("PAYMENT_COUNT_MIN");
            assertThat(condition.status()).isEqualTo(NEEDS_REVIEW);
            assertThat(condition.missingAnswer()).isTrue();
        });
        var json = JsonMapper.builder().build();
        var sixPayments = Map.of("PAYMENT_COUNT", json.readTree("6"));
        var eligible = service.judgeNotice(7L, 1L, sixPayments);
        assertThat(eligible.status()).isEqualTo(ELIGIBLE);
        assertThat(eligible.conditions()).containsExactly(
                new Condition("MONTHLY_INCOME_MAX", "2,500,000원 이하", ELIGIBLE, null, null),
                new Condition("청약통장 납입 횟수", "6회 이상", ELIGIBLE, "청약저축에 6회 이상 납입한 자", 4));
        var ineligible = service.judgeNotice(7L, 1L, Map.of("PAYMENT_COUNT", json.readTree("5.9")));
        assertThat(ineligible.status()).isEqualTo(INELIGIBLE);
        assertThat(ineligible.conditions().getLast().status()).isEqualTo(INELIGIBLE);

        // 기본정보 누락은 추가 답변이 있어도 남고, 기존 기본정보가 불충족이면 신청 불가다.
        when(profile.getMonthlyIncome()).thenReturn(null);
        assertThat(service.judgeNotice(7L, 1L, sixPayments).reviewReason())
                .isEqualTo(ReviewReason.PROFILE_OR_RULES_UNAVAILABLE);
        when(profile.getMonthlyIncome()).thenReturn(2_500_001L);
        assertThat(service.judgeNotice(7L, 1L, sixPayments).status()).isEqualTo(INELIGIBLE);

        // 다른 질문의 코드나 숫자형 질문에 전달한 문자열은 입력 오류다.
        assertThatThrownBy(() -> service.judgeNotice(7L, 1L, Map.of("OTHER_QUESTION", json.readTree("6"))))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.judgeNotice(7L, 1L, Map.of("PAYMENT_COUNT", json.readTree("\"6\""))))
                .isInstanceOf(BusinessException.class);
    }

    @ParameterizedTest
    @EnumSource(value = NoticeExtractStatus.class, names = {"PENDING", "REVIEW_REQUIRED"})
    void reportsUnapprovedNoticeBeforeLookingUpQuestions(NoticeExtractStatus extractStatus) {
        // 추출 대기와 관리자 검수 필요는 모두 승인 전이므로 추가 질문을 조회하지 않는다.
        when(users.findById(7L)).thenReturn(Optional.of(mock(User.class)));
        when(judgments.findNotice(1L)).thenReturn(Optional.of(new NoticeSnapshot(1, "공고", null, extractStatus)));
        var result = service.judgeNotice(7L, 1L, Map.of());
        assertThat(result.status()).isEqualTo(NEEDS_REVIEW);
        assertThat(result.reviewReason()).isEqualTo(ReviewReason.NOTICE_NOT_APPROVED);
        assertThat(result.conditions()).isEmpty();
        verifyNoInteractions(questions);
    }

    @Test
    void recalculatesFromCurrentBasicProfileOnEachRequest() {
        var profile = mock(UserProfile.class);
        when(users.findById(7L)).thenReturn(Optional.of(mock(User.class)));
        when(profiles.findById(7L)).thenReturn(Optional.of(profile));
        when(judgments.findNotices()).thenReturn(List.of(
                new NoticeSnapshot(2, "대기 중인 공고", null, PENDING),
                new NoticeSnapshot(1, "소득 상한 공고", null, APPROVED)
        ));
        when(judgments.findRules()).thenReturn(List.of(incomeRule(1), incomeRule(2)));

        // 월소득이 상한과 같으면 허용한다. 대기 중인 공고는 규칙이 있어도 확인 필요다.
        when(profile.getMonthlyIncome()).thenReturn(2_500_000L);
        assertThat(service.findAll(7L)).containsExactly(
                new JudgmentSummary(2, "대기 중인 공고", NEEDS_REVIEW),
                new JudgmentSummary(1, "소득 상한 공고", ELIGIBLE)
        );

        // 동일한 공고를 다시 요청하면 변경된 기본 정보를 사용한다.
        when(profile.getMonthlyIncome()).thenReturn(2_500_001L);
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
        var notice = new NoticeSnapshot(1, "공고", null, APPROVED);
        var profile = mock(UserProfile.class);
        when(profile.getMonthlyIncome()).thenReturn(2_500_000L);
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
        when(judgments.findNotices()).thenReturn(List.of(new NoticeSnapshot(1, "공고", noticeDate, APPROVED)));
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
                null, "VALUE", new BigDecimal("2500000.00"), null, null, null, null, true);
    }
}
