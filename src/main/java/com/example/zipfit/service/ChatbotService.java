package com.example.zipfit.service;

import com.example.zipfit.client.ClaudeApiClient;
import com.example.zipfit.dto.chatbot.ChatbotConversationDetail;
import com.example.zipfit.dto.chatbot.ChatbotRequest;
import com.example.zipfit.dto.chatbot.ChatbotResponse;
import com.example.zipfit.dto.chatbot.ChatbotResponse.GuideLink;
import com.example.zipfit.dto.chatbot.ChatbotSessionSummary;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.ChatbotRepository;
import com.example.zipfit.repository.NoticeRepository;
import com.example.zipfit.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ChatbotService {
    // 모델이 만든 URL 대신 서버에서 정한 확인 링크를 응답에 담는다.
    private static final List<GuideLink> INPUT_GUIDE_LINKS = List.of(
            new GuideLink("소득 정보 확인 · 국세청 홈택스", "https://www.hometax.go.kr/"),
            new GuideLink("복지서비스 및 모의계산 안내 · 복지로", "https://www.bokjiro.go.kr/ssis-tbu/")
    );

    private final JudgmentService judgmentService;
    private final ChatbotRepository chatbotRepository;
    private final UserRepository userRepository;
    private final NoticeRepository noticeRepository;
    private final ClaudeApiClient claude;

    public ChatbotResponse sendMessage(long userId, ChatbotRequest request) {
        // 후속 질문은 사용자 소유 대화만 열고, 처음 연결한 공고의 범위를 유지한다.
        var session = request.sessionId() == null ? null : chatbotRepository.findSession(userId, request.sessionId());
        Long noticeId = session == null ? request.noticeId() : session.noticeId();
        // 기존 대화의 공고를 바꾸려면 별도의 새 대화를 시작해야 한다.
        if (request.noticeId() != null && !Objects.equals(request.noticeId(), noticeId)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        // answers는 현재 요청의 판정 근거를 계산하는 데만 쓰고 대화 기록에는 질문 본문을 저장한다.
        Map<String, JsonNode> answers = request.answers() == null ? Map.of() : request.answers();
        String message = request.message().strip();
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("question", message);
        context.put("guideLinks", INPUT_GUIDE_LINKS);
        // 공고가 없는 입력 도움 대화에는 공고별 추가 답변을 받을 수 없다.
        if (noticeId == null) {
            if (!answers.isEmpty()) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }
            context.put("conversationType", "INPUT_HELP");
        } else {
            // 기존 규칙 엔진의 결과를 사용하고, 회원 입력은 조건별 비교 결과로만 전달한다.
            var evidence = judgmentService.collectChatbotEvidence(userId, noticeId, answers);
            context.put("conversationType", "NOTICE");
            context.put("judgment", evidence.evaluation().judgment());
            context.put("conditions", evidence.evaluation().conditions());
            context.put("verifiedRules", evidence.verifiedRules());
            noticeRepository.findById(noticeId).ifPresent(notice -> {
                var application = new LinkedHashMap<String, String>();
                application.put("method", notice.getApplyMethod());
                application.put("noticeUrl", notice.getDetailUrl());
                context.put("application", application);
            });
        }
        if (session != null) {
            // 최근 대화는 후속 질문의 맥락으로 전달하고, 현재 판정 근거는 이번 요청에서 새로 계산한다.
            context.put("history", chatbotRepository.findRecentMessages(session.id()));
        }

        var user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        // 최초 이용에 명시적으로 동의했는지 확인한 뒤 외부 모델을 호출한다.
        if (!user.hasChatConsent()) {
            if (!Boolean.TRUE.equals(request.consent())) {
                throw new BusinessException(ErrorCode.CHAT_CONSENT_REQUIRED);
            }
            userRepository.recordChatConsent(userId);
        }

        // Claude가 응답한 뒤에만 질문·답변을 저장한다. 외부 응답을 기다리는 동안 대화 행을 잠그지 않는다.
        var answer = claude.answer(context);
        long sessionId = chatbotRepository.saveTurn(userId, session, noticeId, message, answer);
        return new ChatbotResponse(sessionId, answer.text(), INPUT_GUIDE_LINKS);
    }

    public List<ChatbotSessionSummary> findSessions(long userId) {
        return chatbotRepository.findSessions(userId);
    }

    public ChatbotConversationDetail findConversation(long userId, long sessionId) {
        var conversation = chatbotRepository.findConversation(userId, sessionId);
        return new ChatbotConversationDetail(conversation.sessionId(), conversation.conversationType(),
                conversation.noticeId(), conversation.noticeTitle(),
                chatbotRepository.findConversationMessages(sessionId));
    }

    public void deleteSession(long userId, long sessionId) {
        chatbotRepository.deleteSession(userId, sessionId);
    }
}
