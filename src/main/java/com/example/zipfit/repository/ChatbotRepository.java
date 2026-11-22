package com.example.zipfit.repository;

import com.example.zipfit.client.ClaudeJudgmentClient.ClaudeAnswer;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Types;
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
