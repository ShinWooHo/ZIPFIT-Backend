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

    @Test
    void comparesResidenceRegionAnswerWithAllowedRegions() {
        // 거주 지역 조건은 허용 지역을 쉼표로 이어 저장하고, 회원은 시·도부터 읍·면·동까지 글자로 답한다.
        when(users.findById(7L)).thenReturn(Optional.of(mock(User.class)));
        when(judgments.findNotice(1L)).thenReturn(Optional.of(new NoticeSnapshot(1, "공고", null, APPROVED)));
        when(questions.findByNoticeId(1L)).thenReturn(List.of(new ExtraQuestionResponse(
                "RESIDENCE_REGION", "거주 지역", "주민등록상 거주지를 입력해 주세요.", "REGION", List.of(), null)));
        var regionRule = new Rule(1, null, null, "RESIDENCE_REGION_EQ", "RESIDENCE_REGION",
                null, "VALUE", null, "부산광역시 수영구, 부산광역시 해운대구", null, null, null, true,
                new RuleDisplay("거주 지역", null, "사업대상지역에 주민등록 등재", 2));
        // 신청 제한 사유는 회원 입력과 비교하지 않고 통과로 보되, 내용은 조건 목록에 그대로 보여 준다.
        var exclusionRule = new Rule(1, null, null, "EXCLUSION", null,
                null, "VALUE", null, "외국인은 신청할 수 없음", null, null, null, true,
                new RuleDisplay("신청 제한 사유", null, "외국인은 신청 불가", 3));
        when(judgments.findRules(1L)).thenReturn(List.of(regionRule, exclusionRule));
        var json = JsonMapper.builder().build();

        var pending = service.judgeNotice(7L, 1L, Map.of());
        assertThat(pending.reviewReason()).isEqualTo(ReviewReason.ADDITIONAL_ANSWERS_REQUIRED);

        var eligible = service.judgeNotice(7L, 1L,
                Map.of("RESIDENCE_REGION", json.readTree("\"부산광역시 수영구 광안동\"")));
        assertThat(eligible.status()).isEqualTo(ELIGIBLE);
        assertThat(eligible.conditions()).containsExactly(
                new Condition("거주 지역", "부산광역시 수영구, 부산광역시 해운대구", ELIGIBLE,
                        "사업대상지역에 주민등록 등재", 2),
                new Condition("신청 제한 사유", null, ELIGIBLE, "외국인은 신청 불가", 3));

        assertThat(service.judgeNotice(7L, 1L,
                Map.of("RESIDENCE_REGION", json.readTree("\"부산광역시 남구 대연동\""))).status()).isEqualTo(INELIGIBLE);
        // 시·군·구를 적지 않으면 가릴 수 없다.
        assertThat(service.judgeNotice(7L, 1L,
                Map.of("RESIDENCE_REGION", json.readTree("\"부산광역시\""))).status()).isEqualTo(NEEDS_REVIEW);
        // 글자가 아닌 값이나 빈 글자는 입력 오류다.
        assertThatThrownBy(() -> service.judgeNotice(7L, 1L, Map.of("RESIDENCE_REGION", json.readTree("3"))))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.judgeNotice(7L, 1L, Map.of("RESIDENCE_REGION", json.readTree("\" \""))))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void comparesYoungestChildBirthDateWithNoticeLimit() {
        // "6세 이하 자녀" 조건은 추출할 때 "이 날짜 이후 출생"으로 바뀌어 저장되고, 회원은 막내 자녀 출생일로 답한다.
        when(users.findById(7L)).thenReturn(Optional.of(mock(User.class)));
        when(judgments.findNotice(1L)).thenReturn(Optional.of(new NoticeSnapshot(1, "공고", null, APPROVED)));
        when(questions.findByNoticeId(1L)).thenReturn(List.of(
                new ExtraQuestionResponse("MINOR_CHILD_COUNT", "미성년 자녀 수", "미성년 자녀는 몇 명인가요?",
                        "NUMBER", List.of(), "명"),
                new ExtraQuestionResponse("YOUNGEST_CHILD_BIRTH_DATE", "막내 자녀 출생일",
                        "막내 자녀의 출생일을 입력해 주세요.", "DATE", List.of(), null)));
        var countRule = new Rule(1, null, null, "MINOR_CHILD_COUNT_MIN", "MINOR_CHILD_COUNT",
                null, "VALUE", BigDecimal.ONE, null, null, null, null, true);
        var birthRule = new Rule(1, null, null, "YOUNGEST_CHILD_BIRTH_DATE_MIN", "YOUNGEST_CHILD_BIRTH_DATE",
                null, "VALUE", null, "2019-11-20", null, null, null, true);
        when(judgments.findRules(1L)).thenReturn(List.of(countRule, birthRule));
        var json = JsonMapper.builder().build();

        var bornOnLimit = Map.of("MINOR_CHILD_COUNT", json.readTree("1"),
                "YOUNGEST_CHILD_BIRTH_DATE", json.readTree("\"2019-11-20\""));
        assertThat(service.judgeNotice(7L, 1L, bornOnLimit).status()).isEqualTo(ELIGIBLE);
        var bornADayEarlier = Map.of("MINOR_CHILD_COUNT", json.readTree("1"),
                "YOUNGEST_CHILD_BIRTH_DATE", json.readTree("\"2019-11-19\""));
        assertThat(service.judgeNotice(7L, 1L, bornADayEarlier).status()).isEqualTo(INELIGIBLE);
        // 태아는 출산 예정일로 답한다.
        var expecting = Map.of("MINOR_CHILD_COUNT", json.readTree("1"),
                "YOUNGEST_CHILD_BIRTH_DATE", json.readTree("\"2027-03-01\""));
        assertThat(service.judgeNotice(7L, 1L, expecting).status()).isEqualTo(ELIGIBLE);
        // 자녀가 없으면 출생일을 비워 두어도 자녀 수 0명으로 불충족이 가려진다.
        assertThat(service.judgeNotice(7L, 1L, Map.of("MINOR_CHILD_COUNT", json.readTree("0"))).status())
                .isEqualTo(INELIGIBLE);
    }

    @Test
    void passesExclusionAndInfoRulesWithoutMemberInput() {
        // 신청 제한 사유와 참고 사항은 공통 조건에 있어도 다른 조건의 판정을 확인 필요로 끌어내리지 않는다.
        var profile = mock(UserProfile.class);
        when(users.findById(7L)).thenReturn(Optional.of(mock(User.class)));
        when(profiles.findById(7L)).thenReturn(Optional.of(profile));
        when(judgments.findNotices()).thenReturn(List.of(new NoticeSnapshot(1, "공고", null, APPROVED)));
        var exclusion = new Rule(1, null, null, "EXCLUSION", null,
                null, "VALUE", null, "외국인은 신청할 수 없음", null, null, null, true);
        var info = new Rule(1, null, null, "INFO", null,
                null, "VALUE", null, "입주 전까지 청약통장 가입사실 증명", null, null, null, true);
        when(judgments.findRules()).thenReturn(List.of(incomeRule(1), exclusion, info));

        when(profile.getMonthlyIncome()).thenReturn(2_500_000L);
        assertThat(service.findAll(7L).getFirst().status()).isEqualTo(ELIGIBLE);
        when(profile.getMonthlyIncome()).thenReturn(2_500_001L);
        assertThat(service.findAll(7L).getFirst().status()).isEqualTo(INELIGIBLE);

        // 기타 조건은 비교할 입력이 없어 그대로 확인 필요다.
        var other = new Rule(1, null, null, "OTHER", null,
                null, "VALUE", null, "수급자", null, null, null, true);
        when(judgments.findRules()).thenReturn(List.of(incomeRule(1), exclusion, other));
        when(profile.getMonthlyIncome()).thenReturn(2_500_000L);
        assertThat(service.findAll(7L).getFirst().status()).isEqualTo(NEEDS_REVIEW);
    }

    private Rule incomeRule(long noticeId) {
        return new Rule(noticeId, null, null, "MONTHLY_INCOME_MAX", "MONTHLY_INCOME",
                null, "VALUE", new BigDecimal("2500000.00"), null, null, null, null, true);
    }
}
