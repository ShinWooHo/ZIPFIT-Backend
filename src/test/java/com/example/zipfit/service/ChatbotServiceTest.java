package com.example.zipfit.service;

import com.example.zipfit.client.ClaudeJudgmentClient;
import com.example.zipfit.client.ClaudeJudgmentClient.ClaudeAnswer;
import com.example.zipfit.constant.JudgmentStatus;
import com.example.zipfit.domain.User;
import com.example.zipfit.dto.chatbot.ChatbotRequest;
import com.example.zipfit.dto.judgment.FinalJudgmentResponse;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.ChatbotRepository;
import com.example.zipfit.repository.ChatbotRepository.Message;
import com.example.zipfit.repository.ChatbotRepository.Session;
import com.example.zipfit.repository.UserRepository;
import com.example.zipfit.service.JudgmentService.ChatbotEvidence;
import com.example.zipfit.service.JudgmentService.JudgmentEvidence;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ChatbotServiceTest {
    private final JudgmentService judgments = mock(JudgmentService.class);
    private final ChatbotRepository chats = mock(ChatbotRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ClaudeJudgmentClient claude = mock(ClaudeJudgmentClient.class);
    private final ChatbotService service = new ChatbotService(judgments, chats, users, claude);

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
        assertFalse(result.guideLinks().isEmpty());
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
}
