package com.example.zipfit.service;

import com.example.zipfit.constant.HousingAnswer;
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
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static com.example.zipfit.constant.JudgmentStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class JudgmentServiceTest {
    // 실제 DB 없이 공고, 프로필, 계정 조회 결과를 제어한다.
    private final JudgmentRepository judgments = mock(JudgmentRepository.class);
    private final UserProfileRepository profiles = mock(UserProfileRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final JudgmentService service = new JudgmentService(judgments, profiles, users, JsonMapper.builder().build());

    @Test
    void reusesFinalOnlyWhenBothVersionsMatch() {
        // 두 공고의 현재 규칙 버전을 계산하고 저장 결과의 버전과 비교할 때 사용한다.
        var rule = housingRule(1);
        var date = LocalDate.of(2026, 11, 18);
        var notice = new NoticeSnapshot(1, "공고", date, "APPROVED", null, null, null);
        var secondNotice = new NoticeSnapshot(2, "공고", date, "APPROVED", null, null, null);
        var version = service.rulesVersion(notice, List.of(rule));
        var secondVersion = service.rulesVersion(secondNotice, List.of(housingRule(2)));
        var profile = mock(UserProfile.class);
        // 기본 정보로 다시 판정한 경우에는 본인 무주택 조건을 충족하지 않는다.
        when(profile.getHomelessSelf()).thenReturn(HousingAnswer.FALSE);
        when(profiles.findById(7L)).thenReturn(Optional.of(profile));
        when(users.findById(7L)).thenReturn(Optional.of(mock(User.class)));
        when(judgments.findProfileVersion(7L)).thenReturn("current");
        when(judgments.findRules()).thenReturn(List.of(rule, housingRule(2), housingRule(3)));
        when(judgments.findNotices(7L)).thenReturn(List.of(
                // 유효한 최종 결과, 프로필 변경, 규칙 변경, 조건 없음 순서로 검증한다.
                new NoticeSnapshot(1, "유효", date, "APPROVED", ELIGIBLE, "current", version),
                new NoticeSnapshot(2, "프로필 변경", date, "APPROVED", ELIGIBLE, "old", secondVersion),
                new NoticeSnapshot(3, "조건 변경", null, "APPROVED", ELIGIBLE, "current", "old"),
                new NoticeSnapshot(4, "조건 없음", null, "APPROVED", null, null, null)
        ));

        // 두 버전이 일치한 첫 공고만 저장 상태를 사용해야 한다.
        assertThat(service.findAll(7L)).containsExactly(
                new JudgmentSummary(1, "유효", ELIGIBLE, true),
                new JudgmentSummary(2, "프로필 변경", INELIGIBLE, false),
                new JudgmentSummary(3, "조건 변경", INELIGIBLE, false),
                new JudgmentSummary(4, "조건 없음", NEEDS_REVIEW, false)
        );
    }

    @Test
    void missingIncomeIsUnknownAndExactMaximumQualifies() {
        // 본인 월소득 상한이 250만 원인 승인 공고를 만든다.
        var notice = new NoticeSnapshot(1, "공고", null, "APPROVED", null, null, null);
        var rule = new Rule(1, 1, null, null, null, "MONTHLY_INCOME_MAX", "MONTHLY_INCOME",
                null, "VALUE", new BigDecimal("250.00"), null, null, null, null, true);
        var profile = mock(UserProfile.class);
        var user = mock(User.class);
        // 월소득 미입력은 확인 필요다.
        when(profile.getMonthlyIncome()).thenReturn(null);
        assertThat(BasicJudgment.evaluate(notice, List.of(rule), user, profile)).isEqualTo(NEEDS_REVIEW);

        // 입력한 월소득이 상한과 같으면 조건을 충족한다.
        when(profile.getMonthlyIncome()).thenReturn(250L);
        assertThat(BasicJudgment.evaluate(notice, List.of(rule), user, profile)).isEqualTo(ELIGIBLE);

        // 상한을 넘으면 신청 불가다.
        when(profile.getMonthlyIncome()).thenReturn(251L);
        assertThat(BasicJudgment.evaluate(notice, List.of(rule), user, profile)).isEqualTo(INELIGIBLE);
    }

    @Test
    void readsMaritalStatusFromAccountWithoutProfileOrInputField() {
        // 혼인 상태는 가입 시 저장되므로 input_field 매핑이나 추가 프로필이 없어도 비교한다.
        var notice = new NoticeSnapshot(1, "공고", null, "APPROVED", null, null, null);
        var rule = new Rule(1, 1, null, null, null, "MARITAL_STATUS_EQ", null,
                null, "VALUE", null, "MARRIED", null, null, null, true);
        // 테스트 회원의 계정에는 기혼 상태가 저장돼 있다고 가정한다.
        var user = mock(User.class);
        when(user.getMaritalStatus()).thenReturn(MaritalStatus.MARRIED);

        // 프로필 인수로 null을 넘겨도 계정 값으로 판정할 수 있어야 한다.
        assertThat(BasicJudgment.evaluate(notice, List.of(rule), user, null)).isEqualTo(ELIGIBLE);
    }

    private Rule housingRule(long noticeId) {
        // 주어진 공고에 본인 무주택 여부가 TRUE여야 한다는 검증된 규칙을 연결한다.
        return new Rule(noticeId, 1, null, null, null, "HOMELESS_SELF_EQ", "HOMELESS_SELF",
                null, "VALUE", null, "TRUE", null, null, null, true);
    }
}
