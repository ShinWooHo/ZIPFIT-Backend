package com.example.zipfit.dto.chatbot;

import java.time.LocalDateTime;
import java.util.List;

public record ChatbotConversationDetail(long sessionId, String conversationType, Long noticeId, String noticeTitle,
        List<Message> messages) {
    public record Message(long messageId, String role, String content, LocalDateTime createdAt) {
    }
}