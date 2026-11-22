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
        return ResponseUtil.success(SuccessCode.CHATBOT_ANSWERED,
                chatbotService.sendMessage(principal.userId(), request));
    }
}
