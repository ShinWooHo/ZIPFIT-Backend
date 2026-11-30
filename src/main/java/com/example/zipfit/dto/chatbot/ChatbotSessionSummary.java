package com.example.zipfit.dto.chatbot;

import java.time.LocalDateTime;

public record ChatbotSessionSummary(long sessionId, String conversationType, Long noticeId, String noticeTitle,
        String lastMessage, LocalDateTime lastMessageAt) {
}