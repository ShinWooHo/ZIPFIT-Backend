package com.example.zipfit.dto.chatbot;

import java.util.List;

// sessionId는 다음 질의나 대화 내역 조회에 사용하고, guideLinks는 화면에서 버튼으로 표시할 수 있다.
public record ChatbotResponse(long sessionId, String answer, List<GuideLink> guideLinks) {
    public record GuideLink(String label, String url) {
    }
}
