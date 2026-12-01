package com.example.zipfit.service.notification;

import static com.example.zipfit.constant.JudgmentStatus.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.example.zipfit.dto.judgment.JudgmentSummary;
import com.example.zipfit.repository.NotificationSettingRepository;
import com.example.zipfit.repository.NotificationSettingRepository.RecommendationSubscriber;
import com.example.zipfit.service.JudgmentService;
import com.example.zipfit.service.notification.RecommendationDeliveryStore.NoticeHistory;
import java.net.URI;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RecommendationEmailDispatchServiceTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 23, 9, 0);
    private static final URI FRONTEND = URI.create("https://zipfit.example/");
    private static final String EMAIL = "member@example.org";

    private final NotificationSettingRepository settings = mock(NotificationSettingRepository.class);
    private final JudgmentService judgments = mock(JudgmentService.class);
    private final SmtpRecommendationEmailSender sender = mock(SmtpRecommendationEmailSender.class);
    private final RecommendationDeliveryStore deliveries = mock(RecommendationDeliveryStore.class);
    private final RecommendationEmailDispatchService dispatch =
            new RecommendationEmailDispatchService(settings, judgments, sender, deliveries);

    @BeforeEach
    void subscribeMember() {
        var subscriber = mock(RecommendationSubscriber.class);
        when(subscriber.getUserId()).thenReturn(1L);
        when(subscriber.getEmail()).thenReturn(EMAIL);
        when(settings.findRecommendationSubscribers()).thenReturn(List.of(subscriber));
        when(deliveries.reserve(1, NOW.toLocalDate())).thenReturn(true);
        when(sender.sendMessage(eq(EMAIL), anyString(), anyString(), anyString())).thenReturn(true);
    }

    @Test
    void firstMessageGroupsEligibleAndReviewNotices() {
        var eligible = new JudgmentSummary(10, "신청 가능 A", ELIGIBLE);
        var review = new JudgmentSummary(11, "확인 필요 B", NEEDS_REVIEW);
        when(deliveries.findCandidates(1, NOW.toLocalDate())).thenReturn(Map.of(
                10L, new NoticeHistory(10, null, null, null),
                11L, new NoticeHistory(11, null, null, null),
                12L, new NoticeHistory(12, null, null, null)));
        when(judgments.findAll(1)).thenReturn(List.of(eligible, review,
                new JudgmentSummary(12, "신청 불가 C", INELIGIBLE)));

        assertEquals(0, dispatch.sendRecommendations(FRONTEND, NOW));

        verify(sender).sendMessage(eq(EMAIL), anyString(), argThat(body ->
                body.contains("[신청 가능]\n- 신청 가능 A\n  https://zipfit.example/notices/10")
                        && body.contains("[확인 필요]\n- 확인 필요 B")
                        && !body.contains("신청 불가 C")), argThat(html ->
                html.contains("<a href=\"https://zipfit.example/notices/10\">공고 상세 보기</a>")
                        && html.contains("<a href=\"https://zipfit.example/notices/11\">공고 상세 보기</a>")
                        && !html.contains("/notices/12")));
        verifyNoMoreInteractions(sender);
        verify(deliveries).recordResult(eq(1L), eq(true), any(),
                eq(List.of(eligible, review)), eq(List.of()));
    }

    @Test
    void combinesNewAndUpgradedNoticesWithDueReminders() {
        var upgraded = new JudgmentSummary(10, "상태 변경", ELIGIBLE);
        var due = new JudgmentSummary(11, "리마인드 대상", ELIGIBLE);
        var fresh = new JudgmentSummary(15, "신규 공고", NEEDS_REVIEW);
        when(deliveries.findCandidates(1, NOW.toLocalDate())).thenReturn(Map.of(
                10L, new NoticeHistory(10, NEEDS_REVIEW, NOW.minusDays(2), null),
                11L, new NoticeHistory(11, ELIGIBLE, NOW.minusDays(7), null),
                12L, new NoticeHistory(12, ELIGIBLE, NOW.minusDays(6), null),
                13L, new NoticeHistory(13, ELIGIBLE, NOW.minusDays(8), NOW.minusDays(8)),
                15L, new NoticeHistory(15, null, null, null)));
        when(judgments.findAll(1)).thenReturn(List.of(upgraded, due, fresh,
                new JudgmentSummary(12, "아직 이른 공고", ELIGIBLE),
                new JudgmentSummary(13, "이미 다시 안내한 공고", ELIGIBLE),
                new JudgmentSummary(14, "대상 외 공고", ELIGIBLE)));

        assertEquals(0, dispatch.sendRecommendations(FRONTEND, NOW));

        verify(sender).sendMessage(eq(EMAIL), anyString(), argThat(body ->
                body.contains("[신청 가능]\n- 상태 변경 (확인 필요 → 신청 가능)")
                        && body.contains("[확인 필요]\n- 신규 공고")
                        && body.contains("[다시 확인할 공고]\n- 리마인드 대상")
                        && !body.contains("아직 이른 공고")
                        && !body.contains("이미 다시 안내한 공고")
                        && !body.contains("대상 외 공고")), argThat(html ->
                html.contains("<h2>다시 확인할 공고</h2>")
                        && html.contains("<a href=\"https://zipfit.example/notices/11\">공고 상세 보기</a>")));
        verifyNoMoreInteractions(sender);
        verify(deliveries).recordResult(eq(1L), eq(true), any(),
                eq(List.of(upgraded, fresh)), eq(List.of(due)));
    }

    @Test
    void skipsUnchangedListsAndDoesNotSendWithoutDailyReservation() {
        var eligible = new JudgmentSummary(10, "신청 가능", ELIGIBLE);
        when(judgments.findAll(1)).thenReturn(List.of(eligible));
        when(deliveries.findCandidates(1, NOW.toLocalDate())).thenReturn(
                Map.of(10L, new NoticeHistory(10, ELIGIBLE, NOW.minusDays(1), null)),
                Map.of(10L, new NoticeHistory(10, null, null, null)));

        assertEquals(0, dispatch.sendRecommendations(FRONTEND, NOW));
        verify(deliveries, never()).reserve(1, NOW.toLocalDate());

        when(deliveries.reserve(1, NOW.toLocalDate())).thenReturn(false);
        assertEquals(0, dispatch.sendRecommendations(FRONTEND, NOW));
        verifyNoInteractions(sender);
    }
}
