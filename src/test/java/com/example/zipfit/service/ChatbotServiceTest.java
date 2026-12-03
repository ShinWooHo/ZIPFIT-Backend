package com.example.zipfit.service;

import com.example.zipfit.client.ClaudeApiClient;
import com.example.zipfit.client.ClaudeApiClient.ClaudeAnswer;
import com.example.zipfit.constant.JudgmentStatus;
import com.example.zipfit.domain.Notice;
import com.example.zipfit.domain.User;
import com.example.zipfit.dto.chatbot.ChatbotConversationDetail;
import com.example.zipfit.dto.chatbot.ChatbotRequest;
import com.example.zipfit.dto.chatbot.ChatbotResponse.GuideLink;
import com.example.zipfit.dto.chatbot.ChatbotSessionSummary;
import com.example.zipfit.dto.judgment.FinalJudgmentResponse;
import com.example.zipfit.dto.judgment.FinalJudgmentResponse.ReviewReason;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.ChatbotRepository;
import com.example.zipfit.repository.ChatbotRepository.Message;
import com.example.zipfit.repository.ChatbotRepository.Session;
import com.example.zipfit.repository.NoticeRepository;
import com.example.zipfit.repository.UserRepository;
import com.example.zipfit.service.JudgmentService.ChatbotEvidence;
import com.example.zipfit.service.JudgmentService.JudgmentEvidence;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ChatbotServiceTest {
    private final JudgmentService judgments = mock(JudgmentService.class);
    private final ChatbotRepository chats = mock(ChatbotRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final NoticeRepository notices = mock(NoticeRepository.class);
    private final ClaudeApiClient claude = mock(ClaudeApiClient.class);
    private final ChatbotService service = new ChatbotService(judgments, chats, users, notices, claude);

    @Test
    void sendsApplicationInformationForNoticeUnderReview() {
        var judgment = new FinalJudgmentResponse(20L, JudgmentStatus.NEEDS_REVIEW, ReviewReason.NOTICE_NOT_APPROVED);
        when(judgments.collectChatbotEvidence(7L, 20L, Map.of()))
                .thenReturn(new ChatbotEvidence(new JudgmentEvidence(judgment, List.of()), List.of()));
        var notice = mock(Notice.class);
        when(notice.getApplyMethod()).thenReturn("온라인 접수");
        when(notice.getDetailUrl()).thenReturn("https://example.com/notice/20");
        when(notices.findById(20L)).thenReturn(Optional.of(notice));
        var user = mock(User.class);
        when(user.hasChatConsent()).thenReturn(true);
        when(users.findById(7L)).thenReturn(Optional.of(user));
        when(claude.answer(anyMap())).thenAnswer(invocation -> {
            Map<?, ?> context = invocation.getArgument(0);
            assertEquals(Map.of("method", "온라인 접수", "noticeUrl", "https://example.com/notice/20"),
                    context.get("application"));
            assertEquals(List.of(), context.get("verifiedRules"));
            return new ClaudeAnswer("온라인 접수입니다.", "chat-model", 50, 10);
        });

        service.sendMessage(7L, new ChatbotRequest("신청은 어디서 해요?", 20L, null, null, null));
    }

    @Test
    void continuesOwnedNoticeSessionWithServerJudgmentAndRecentHistory() {
        var session = new Session(10L, 20L);
        var judgment = new FinalJudgmentResponse(20L, JudgmentStatus.ELIGIBLE, null);
        var evidence = new ChatbotEvidence(new JudgmentEvidence(judgment, List.of()), List.of());
        var history = List.of(new Message("user", "이 공고 조건은 뭐예요?"));
        var answer = new ClaudeAnswer("신청 가능으로 판정됐어요.", "chat-model", 150, 25);
        var user = mock(User.class);
        when(user.hasChatConsent()).thenReturn(true);
        when(users.findById(7L)).thenReturn(Optional.of(user));
        when(chats.findSession(7L, 10L)).thenReturn(session);
        when(chats.findRecentMessages(10L)).thenReturn(history);
        when(judgments.collectChatbotEvidence(7L, 20L, Map.of())).thenReturn(evidence);
        when(claude.answer(anyMap())).thenAnswer(invocation -> {
            Map<?, ?> context = invocation.getArgument(0);
            assertEquals(judgment, context.get("judgment"));
            assertEquals(history, context.get("history"));
            assertEquals("신청할 수 있어요?", context.get("question"));
            return answer;
        });
        when(chats.saveTurn(7L, session, 20L, "신청할 수 있어요?", answer)).thenReturn(10L);

        var result = service.sendMessage(7L, new ChatbotRequest(" 신청할 수 있어요? ", null, 10L, null, null));

        assertEquals(10L, result.sessionId());
        assertEquals(answer.text(), result.answer());
        assertEquals(List.of(), result.guideLinks());
    }

    @Test
    void returnsOnlyProfileLinksRelevantToTheQuestion() {
        String question = "월소득과 차량가액은 어디서 확인해요?";
        var expectedLinks = List.of(
                new GuideLink("홈택스에서 소득금액증명 확인하기",
                        "https://hometax.go.kr/websquare/websquare.html?w2xPath=/ui/pp/index_pp.xml&tmIdx=02&tm2lIdx=0206000000&tm3lIdx=0206070000"),
                new GuideLink("보험개발원에서 차량기준가액 확인하기", "https://www.kidi.or.kr/user/car/carprice.do"));
        var user = mock(User.class);
        when(user.hasChatConsent()).thenReturn(true);
        when(users.findById(7L)).thenReturn(Optional.of(user));
        var answer = new ClaudeAnswer("마이페이지의 입력 도움을 참고해 주세요.", "chat-model", 50, 10);
        when(claude.answer(anyMap())).thenAnswer(invocation -> {
            Map<?, ?> context = invocation.getArgument(0);
            assertEquals(expectedLinks, context.get("guideLinks"));
            return answer;
        });

        var result = service.sendMessage(7L, new ChatbotRequest(question, null, null, null, null));

        assertEquals(expectedLinks, result.guideLinks());
    }

    @Test
    void returnLinksForNoticeExtraQuestion() {

        String question = "막내 자녀 출생일이랑 청약통장 납입 횟수는 어디서 확인하나요?";
        var expectedLinks = List.of(new GuideLink("전자가족관계등록시스템에서 가족관계증명서 확인하기",
                "https://efamily.scourt.go.kr"),
                new GuideLink("청약홈에서 청약통장 납입 횟수 확인하기",
                        "https://www.applyhome.co.kr"));
        var user = mock(User.class);
        when(user.hasChatConsent()).thenReturn(true);
        when(users.findById(7L)).thenReturn(Optional.of(user));
        var answer = new ClaudeAnswer("가족관계증명서와 청약홈에서 확인할 수 있습니다.", "chat-model", 50, 10);

        when(claude.answer(anyMap())).thenAnswer(invocation -> {
            Map<?, ?> context = invocation.getArgument(0);
            assertEquals(expectedLinks, context.get("guideLinks"));
            return answer;
        });

        var result = service.sendMessage(7L, new ChatbotRequest(question, null, null, null, null));
        assertEquals(expectedLinks, result.guideLinks());
    }

    @Test
    void usesThePreviousUserQuestionForRelevantFollowUpLinks() {
        String question = "그건 어디서 볼 수 있어?";
        var session = new Session(10L, null);
        var history = List.of(new Message("user", "가구원 수는 어디서 확인해요?"),
                new Message("assistant", "등본에서 확인할 수 있어요."));
        var expectedLinks = List.of(new GuideLink("정부24에서 주민등록등본 확인하기",
                "https://www.gov.kr/mw/AA020InfoCappView.do?HighCtgCD=A01010001&CappBizCD=13100000015"));
        when(chats.findSession(7L, 10L)).thenReturn(session);
        when(chats.findRecentMessages(10L)).thenReturn(history);
        var user = mock(User.class);
        when(user.hasChatConsent()).thenReturn(true);
        when(users.findById(7L)).thenReturn(Optional.of(user));
        var answer = new ClaudeAnswer("정부24에서 확인할 수 있어요.", "chat-model", 50, 10);
        when(claude.answer(anyMap())).thenAnswer(invocation -> {
            Map<?, ?> context = invocation.getArgument(0);
            assertEquals(expectedLinks, context.get("guideLinks"));
            assertEquals(history, context.get("history"));
            return answer;
        });

        var result = service.sendMessage(7L, new ChatbotRequest(question, null, 10L, null, null));

        assertEquals(expectedLinks, result.guideLinks());
    }

    @Test
    void stopsBeforeReadingJudgmentOrCallingClaudeForAnotherUsersSession() {
        when(chats.findSession(7L, 10L)).thenThrow(new BusinessException(ErrorCode.CHAT_SESSION_NOT_FOUND));

        var failure = assertThrows(BusinessException.class,
                () -> service.sendMessage(7L, new ChatbotRequest("도와주세요", null, 10L, null, null)));

        assertEquals(ErrorCode.CHAT_SESSION_NOT_FOUND, failure.getErrorCode());
        verifyNoInteractions(judgments, users, claude);
    }

    @Test
    void doesNotCreateSessionWhenClaudeFails() {
        when(users.findById(7L)).thenReturn(Optional.of(mock(User.class)));
        when(claude.answer(anyMap())).thenThrow(new BusinessException(ErrorCode.CHATBOT_UNAVAILABLE));

        assertThrows(BusinessException.class,
                () -> service.sendMessage(7L, new ChatbotRequest("소득은 어디서 확인해요?", null, null, null, true)));

        verifyNoInteractions(chats);
    }

    @Test
    void requiresConsentBeforeSendingQuestionOrSavingConversation() {
        when(users.findById(7L)).thenReturn(Optional.of(mock(User.class)));

        var failure = assertThrows(BusinessException.class,
                () -> service.sendMessage(7L, new ChatbotRequest("소득은 어디서 확인해요?", null, null, null, null)));

        assertEquals(ErrorCode.CHAT_CONSENT_REQUIRED, failure.getErrorCode());
        verifyNoInteractions(chats, claude);
    }

    @Test
    void listsOnlySessionsForTheAuthenticatedUser() {
        var sessions = List.of(new ChatbotSessionSummary(10L, "NOTICE", 20L, "청년 임대주택 모집",
                "신청 자격을 알려주세요", LocalDateTime.parse("2026-11-30T10:05:00")));
        when(chats.findSessions(7L)).thenReturn(sessions);

        assertEquals(sessions, service.findSessions(7L));
    }

    @Test
    void returnsOwnedConversationWithChronologicalMessages() {
        var createdAt = LocalDateTime.parse("2026-11-30T10:00:00");
        var conversation = new ChatbotConversationDetail(10L, "NOTICE", 20L, "청년 임대주택 모집", List.of());
        var messages = List.of(new ChatbotConversationDetail.Message(1L, "user", "신청 자격을 알려주세요", createdAt),
                new ChatbotConversationDetail.Message(2L, "assistant", "공고 조건을 확인해 볼게요.", createdAt.plusMinutes(1)));
        when(chats.findConversation(7L, 10L)).thenReturn(conversation);
        when(chats.findConversationMessages(10L)).thenReturn(messages);

        var result = service.findConversation(7L, 10L);

        assertEquals(10L, result.sessionId());
        assertEquals("NOTICE", result.conversationType());
        assertEquals(20L, result.noticeId());
        assertEquals("청년 임대주택 모집", result.noticeTitle());
        assertEquals(messages, result.messages());
    }

    @Test
    void doesNotReadMessagesWhenConversationIsNotOwned() {
        when(chats.findConversation(7L, 10L)).thenThrow(new BusinessException(ErrorCode.CHAT_SESSION_NOT_FOUND));

        var failure = assertThrows(BusinessException.class, () -> service.findConversation(7L, 10L));

        assertEquals(ErrorCode.CHAT_SESSION_NOT_FOUND, failure.getErrorCode());
        verify(chats, never()).findConversationMessages(10L);
        verifyNoInteractions(claude);
    }

    @Test
    void deletesOnlyTheAuthenticatedUsersConversation() {
        service.deleteSession(7L, 10L);

        verify(chats).deleteSession(7L, 10L);
    }
}
