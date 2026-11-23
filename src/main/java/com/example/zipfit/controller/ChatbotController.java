package com.example.zipfit.controller;

import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.dto.chatbot.ChatbotRequest;
import com.example.zipfit.dto.chatbot.ChatbotResponse;
import com.example.zipfit.jwt.JwtPrincipal;
import com.example.zipfit.service.ChatbotService;
import com.example.zipfit.util.ResponseUtil;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ChatbotController {
    private final ChatbotService chatbotService;

    // 18번 챗봇 질의응답. 회원 번호는 요청 본문 대신 인증된 JWT에서 가져온다.
    @PostMapping("/chatbot/messages")
    public ResponseEntity<ApiResponse<ChatbotResponse>> sendMessage(
            @AuthenticationPrincipal JwtPrincipal principal, @Valid @RequestBody ChatbotRequest request) {
        // @Valid가 질문 본문과 번호를 검사하고, 서비스가 답변 생성과 대화 저장을 마친 뒤 응답한다.
        return ResponseUtil.success(SuccessCode.CHATBOT_ANSWERED,
                chatbotService.sendMessage(principal.userId(), request));
    }
}
