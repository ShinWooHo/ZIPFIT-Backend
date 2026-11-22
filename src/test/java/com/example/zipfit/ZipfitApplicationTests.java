package com.example.zipfit;

import com.example.zipfit.client.ClaudeJudgmentClient.ClaudeAnswer;
import com.example.zipfit.repository.ChatbotRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class ZipfitApplicationTests {

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private ChatbotRepository chats;

    @Test
    void contextLoads() {
    }

    @Test
    @Transactional
    void storesQuestionAndAnswerInTheSameSession() {
        var key = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO users (marital_status) VALUES ('SINGLE')").update(key, "user_id");
        long userId = key.getKey().longValue();
        var answer = new ClaudeAnswer("안내 답변", "chat-model", 32, 12);

        long id = chats.saveTurn(userId, null, null, "소득 확인 방법", answer);
        var session = chats.findSession(userId, id);
        assertEquals(id, chats.saveTurn(userId, session, null, "추가 질문", answer));
        assertEquals(List.of("user", "assistant", "user", "assistant"),
                chats.findRecentMessages(id).stream().map(ChatbotRepository.Message::role).toList());
    }

}
