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
import com.example.zipfit.repository.ChatbotRepository.Message;
import com.example.zipfit.repository.NoticeRepository;
import com.example.zipfit.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ChatbotService {
    // 마이페이지의 추가 정보 항목별 확인 사이트와 같은 주소를 사용한다.
    private static final List<GuideRule> PROFILE_GUIDE_RULES = List.of(
            new GuideRule(new GuideLink("정부24에서 주민등록등본 확인하기",
                    "https://www.gov.kr/mw/AA020InfoCappView.do?HighCtgCD=A01010001&CappBizCD=13100000015"),
                    List.of("생년월일", "나이", "몇 살", "연령", "주민등록등본", "가구원", "세대원", "등본", "거주", "사는 곳", "전입", "주민등록 주소")),
            new GuideRule(new GuideLink("청약홈에서 주택소유 확인하기",
                    "https://www.applyhome.co.kr/ap/apd/selectHousePosesnList.do"),
                    List.of("무주택", "주택 소유", "주택소유", "주택 보유", "집 소유", "집이 있", "집을 보유",
                            "집을 가지고", "분양권", "입주권", "청약홈")),
            new GuideRule(new GuideLink("홈택스에서 소득금액증명 확인하기",
                    "https://hometax.go.kr/websquare/websquare.html?w2xPath=/ui/pp/index_pp.xml&tmIdx=02&tm2lIdx=0206000000&tm3lIdx=0206070000"),
                    List.of("소득", "월급", "급여", "연봉", "근로소득", "월수입", "세전", "세후")),
            new GuideRule(new GuideLink("마이홈 자가진단에서 자산 기준 확인하기",
                    "https://www.myhome.go.kr/hws/portal/dgn/selectSelfDiagnosisIntroView.do"),
                    List.of("총자산", "자산", "재산", "부동산", "예금", "적금", "주식", "금융자산")),
            new GuideRule(new GuideLink("보험개발원에서 차량기준가액 확인하기",
                    "https://www.kidi.or.kr/user/car/carprice.do"),
                    List.of("자동차", "차량", "차값", "중고차", "차량가액", "자동차가액"))
    );

    // 공고별 추가 질문(자녀 · 청약통장)의 확인 사이트. input_field의 check_url과 같은 주소를 사용한다.
    // 거주 지역은 위 정부24 등본 링크로 안내한다. '내 정보 전체' 질문(ALL_PROFILE_GUIDE_LINKS)에는 넣지 않는다.
    private static final List<GuideRule> EXTRA_QUESTION_GUIDE_RULES = List.of(
            new GuideRule(new GuideLink("전자가족관계등록시스템에서 가족관계증명서 확인하기",
                    "https://efamily.scourt.go.kr"),
                    List.of("자녀", "출생일", "출산", "태아", "가족관계")),
            new GuideRule(new GuideLink("청약홈에서 청약통장 납입 횟수 확인하기",
                    "https://www.applyhome.co.kr"),
                    List.of("청약통장", "납입", "순위확인"))
    );

    private static final List<GuideLink> ALL_PROFILE_GUIDE_LINKS = PROFILE_GUIDE_RULES.stream()
            .map(GuideRule::link).toList();
    private static final List<String> GENERAL_PROFILE_QUESTION_KEYWORDS =
            List.of("내 정보", "추가 정보", "입력 정보", "입력한 정보", "마이페이지", "프로필", "각 항목");
    private static final List<String> FOLLOW_UP_QUESTION_KEYWORDS =
            List.of("그거", "그건", "그 정보", "그 항목", "해당 정보", "어디서 확인", "어디서 볼", "확인 사이트", "링크 알려");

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
        Map<String, JsonNode> answers = request.answers() == null ? Map.of() : request.answers();
        String message = request.message().strip();
        List<Message> history = session == null ? List.of() : chatbotRepository.findRecentMessages(session.id());
        List<GuideLink> guideLinks = findGuideLinks(message, history);
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("question", message);
        context.put("guideLinks", guideLinks);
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
            context.put("history", history);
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

        // 범위 밖 질문이라 거절한 답에는 안내 링크를 붙이지 않는다. (질문에 '소득' 같은 단어가 있어도 링크는 맞지 않음)
        List<GuideLink> shownLinks = ClaudeApiClient.OUT_OF_SCOPE_ANSWER.equals(answer.text()) ? List.of() :
                guideLinks;
        return new ChatbotResponse(sessionId, answer.text(), shownLinks);
    }

    private static List<GuideLink> findGuideLinks(String question, List<Message> history) {
        String normalizedQuestion = question.toLowerCase(Locale.ROOT);
        List<GuideLink> matchingLinks = findGuideLinksForQuestion(normalizedQuestion);
        if (!matchingLinks.isEmpty()
                || FOLLOW_UP_QUESTION_KEYWORDS.stream().noneMatch(normalizedQuestion::contains)) {
            return matchingLinks;
        }
        return history.stream()
                .filter(message -> "user".equals(message.role()))
                .map(Message::content)
                .filter(Objects::nonNull)
                .reduce((first, next) -> next)
                .map(previousQuestion -> findGuideLinksForQuestion(previousQuestion.toLowerCase(Locale.ROOT)))
                .orElseGet(List::of);
    }

    private static List<GuideLink> findGuideLinksForQuestion(String normalizedQuestion) {
        List<GuideLink> matchingLinks = matchingGuideLinks(normalizedQuestion);
        if (!matchingLinks.isEmpty()) {
            return matchingLinks;
        }
        return GENERAL_PROFILE_QUESTION_KEYWORDS.stream().anyMatch(normalizedQuestion::contains)
                ? ALL_PROFILE_GUIDE_LINKS
                : List.of();
    }

    private static List<GuideLink> matchingGuideLinks(String normalizedQuestion) {
        return java.util.stream.Stream.concat(PROFILE_GUIDE_RULES.stream(), EXTRA_QUESTION_GUIDE_RULES.stream())
                .filter(rule -> rule.keywords().stream().anyMatch(normalizedQuestion::contains))
                .map(GuideRule::link)
                .toList();
    }

    private record GuideRule(GuideLink link, List<String> keywords) {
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
