package com.example.zipfit.repository;

import com.example.zipfit.client.ClaudeApiClient.ClaudeAnswer;
import com.example.zipfit.dto.chatbot.ChatbotConversationDetail;
import com.example.zipfit.dto.chatbot.ChatbotSessionSummary;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Types;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Repository
@RequiredArgsConstructor
public class ChatbotRepository {
    private final JdbcClient jdbc;

    public Session findSession(long userId, long sessionId) {
        // 대화 번호와 회원 번호가 모두 일치해야 기존 대화를 사용할 수 있다.
        return jdbc.sql("""
                SELECT session_id, notice_id FROM chat_session
                WHERE session_id = :sessionId AND user_id = :userId
                """).param("sessionId", sessionId).param("userId", userId)
                .query((row, index) -> new Session(row.getLong("session_id"), row.getObject("notice_id", Long.class)))
                .optional().orElseThrow(() -> new BusinessException(ErrorCode.CHAT_SESSION_NOT_FOUND));
    }

    public List<Message> findRecentMessages(long sessionId) {
        // Claude에 전달할 최근 12개를 고른 뒤 시간순으로 되돌린다.
        // 각 본문은 전달할 때만 2,000자로 줄이고 DB에 저장된 메시지는 그대로 둔다.
        return jdbc.sql("""
                SELECT role, LEFT(content, 2000) AS content FROM chat_message
                WHERE session_id = :sessionId AND role IN ('user', 'assistant') AND content IS NOT NULL
                ORDER BY message_id DESC LIMIT 12
                """).param("sessionId", sessionId)
                .query((row, index) -> new Message(row.getString("role"), row.getString("content")))
                .list().reversed();
    }

    public List<ChatbotSessionSummary> findSessions(long userId) {
        // 공고명과 마지막 메시지 미리보기를 포함하고, 최근 활동순으로 정렬한다.
        return jdbc.sql("""
                SELECT s.session_id, s.conversation_type, s.notice_id, n.title AS notice_title,
                       (SELECT LEFT(last_message.content, 100) FROM chat_message last_message
                        WHERE last_message.session_id = s.session_id
                          AND last_message.role IN ('user', 'assistant') AND last_message.content IS NOT NULL
                        ORDER BY last_message.message_id DESC LIMIT 1) AS last_message,
                       COALESCE(MAX(m.created_at), s.created_at) AS last_message_at
                FROM chat_session s
                LEFT JOIN notice n ON n.notice_id = s.notice_id
                LEFT JOIN chat_message m ON m.session_id = s.session_id
                WHERE s.user_id = :userId
                GROUP BY s.session_id, s.conversation_type, s.notice_id, n.title, s.created_at
                ORDER BY last_message_at DESC, s.session_id DESC
                """).param("userId", userId)
                .query((row, index) -> new ChatbotSessionSummary(
                        row.getLong("session_id"), row.getString("conversation_type"),
                        row.getObject("notice_id", Long.class), row.getString("notice_title"),
                        row.getString("last_message"),
                        row.getObject("last_message_at", LocalDateTime.class)))
                .list();
    }

    public ChatbotConversationDetail findConversation(long userId, long sessionId) {
        // 세션 소유자를 확인하면서 상세 헤더를 조회한다. 다른 회원의 대화는 없는 대화처럼 처리한다.
        return jdbc.sql("""
                SELECT s.session_id, s.conversation_type, s.notice_id, n.title AS notice_title
                FROM chat_session s
                LEFT JOIN notice n ON n.notice_id = s.notice_id
                WHERE s.session_id = :sessionId AND s.user_id = :userId
                """).param("sessionId", sessionId).param("userId", userId)
                .query((row, index) -> new ChatbotConversationDetail(
                        row.getLong("session_id"), row.getString("conversation_type"),
                        row.getObject("notice_id", Long.class), row.getString("notice_title"),
                        List.of()))
                .optional().orElseThrow(() -> new BusinessException(ErrorCode.CHAT_SESSION_NOT_FOUND));
    }

    public List<ChatbotConversationDetail.Message> findConversationMessages(long sessionId) {
        return jdbc.sql("""
                SELECT message_id, role, content, created_at FROM chat_message
                WHERE session_id = :sessionId AND role IN ('user', 'assistant') AND content IS NOT NULL
                ORDER BY message_id
                """).param("sessionId", sessionId)
                .query((row, index) -> new ChatbotConversationDetail.Message(
                        row.getLong("message_id"), row.getString("role"), row.getString("content"),
                        row.getObject("created_at", LocalDateTime.class)))
                .list();
    }

    @Transactional
    public void deleteSession(long userId, long sessionId) {
        // user_id 조건으로 다른 회원의 대화는 삭제하지 않으며, DB가 메시지를 FK cascade로 함께 지운다.
        int deleted = jdbc.sql("""
                DELETE FROM chat_session WHERE session_id = :sessionId AND user_id = :userId
                """).param("sessionId", sessionId).param("userId", userId).update();
        if (deleted == 0) {
            throw new BusinessException(ErrorCode.CHAT_SESSION_NOT_FOUND);
        }
    }

    // 새 대화 생성과 질문·답변 저장을 한 트랜잭션으로 묶어 중간 실패 시 함께 되돌린다.
    @Transactional
    public long saveTurn(long userId, Session session, Long noticeId, String question, ClaudeAnswer answer) {
        long sessionId;
        if (session == null) {
            // 새 대화의 PK를 DB에서 받은 뒤 질문과 답변의 session_id로 사용한다.
            var keys = new GeneratedKeyHolder();
            jdbc.sql("""
                    INSERT INTO chat_session (user_id, conversation_type, notice_id, created_at)
                    VALUES (:userId, :type, :noticeId, CURRENT_TIMESTAMP)
                    """).param("userId", userId).param("type", noticeId == null ? "INPUT_HELP" : "NOTICE")
                    .param("noticeId", noticeId, Types.BIGINT).update(keys, "session_id");
            sessionId = Objects.requireNonNull(keys.getKey()).longValue();
        } else {
            // Claude 호출 도중 대화가 삭제됐을 수 있으므로 소유권을 재확인한다.
            // FOR UPDATE는 같은 대화에 저장하는 동안 다른 저장·삭제 트랜잭션과 순서를 맞춘다.
            sessionId = jdbc.sql("""
                    SELECT session_id FROM chat_session
                    WHERE session_id = :sessionId AND user_id = :userId FOR UPDATE
                    """).param("sessionId", session.id()).param("userId", userId)
                    .query(Long.class).optional()
                    .orElseThrow(() -> new BusinessException(ErrorCode.CHAT_SESSION_NOT_FOUND));
        }

        // 질문과 답변은 별도 행이다. role은 발신자이고 모델·토큰 정보는 답변 행에만 기록한다.
        insertMessage(sessionId, "user", question, null, null, null);
        insertMessage(sessionId, "assistant", answer.text(), answer.model(), answer.inputTokens(), answer.outputTokens());
        return sessionId;
    }

    private void insertMessage(long sessionId, String role, String content, String model,
            Integer inputTokens, Integer outputTokens) {
        jdbc.sql("""
                INSERT INTO chat_message (session_id, role, content, model, input_tokens, output_tokens, created_at)
                VALUES (:sessionId, :role, :content, :model, :inputTokens, :outputTokens, CURRENT_TIMESTAMP)
                """).param("sessionId", sessionId).param("role", role).param("content", content)
                .param("model", model, Types.VARCHAR).param("inputTokens", inputTokens, Types.INTEGER)
                .param("outputTokens", outputTokens, Types.INTEGER).update();
    }

    public record Session(long id, Long noticeId) {
    }

    public record Message(String role, String content) {
    }
}
