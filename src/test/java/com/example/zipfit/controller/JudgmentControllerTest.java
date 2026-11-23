package com.example.zipfit.controller;

import com.example.zipfit.client.ClaudeApiClient;
import com.example.zipfit.constant.Role;
import com.example.zipfit.dto.judgment.FinalJudgmentResponse;
import com.example.zipfit.dto.judgment.FinalJudgmentResponse.Condition;
import com.example.zipfit.error.GlobalExceptionHandler;
import com.example.zipfit.jwt.JwtPrincipal;
import com.example.zipfit.service.JudgmentService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;
import java.util.List;

import static com.example.zipfit.constant.JudgmentStatus.ELIGIBLE;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class JudgmentControllerTest {
    @Test
    void submitsAnswersForOneNotice() throws Exception {
        // 인증 필터가 넣는 회원 정보를 준비하고, 컨트롤러에서 실제 JSON 요청을 읽도록 연결한다.
        var service = mock(JudgmentService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new JudgmentController(service, mock(ClaudeApiClient.class)))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        var payment = JsonMapper.builder().build().readTree("6");
        when(service.judgeNotice(7L, 29L, Map.of("PAYMENT_COUNT", payment)))
                .thenReturn(new FinalJudgmentResponse(29L, ELIGIBLE, null, List.of(
                        new Condition("청약통장 납입 횟수", "6회 이상", ELIGIBLE, "청약저축에 6회 이상 납입한 자", 4))));

        var principal = new JwtPrincipal(7L, Role.USER);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null));
        try {
            // 주소의 공고 번호와 회원 번호, 숫자 답변이 모두 서비스에 전달돼야 판정이 반환된다.
            mvc.perform(post("/notices/29/judgment").contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"answers":{"PAYMENT_COUNT":6}}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("FINAL_JUDGMENT_EVALUATED"))
                    .andExpect(jsonPath("$.data.noticeId").value(29))
                    .andExpect(jsonPath("$.data.status").value("ELIGIBLE"))
                    .andExpect(jsonPath("$.data.conditions[0].label").value("청약통장 납입 횟수"))
                    .andExpect(jsonPath("$.data.conditions[0].criterion").value("6회 이상"))
                    .andExpect(jsonPath("$.data.conditions[0].status").value("ELIGIBLE"))
                    .andExpect(jsonPath("$.data.conditions[0].quote").value("청약저축에 6회 이상 납입한 자"))
                    .andExpect(jsonPath("$.data.conditions[0].quotePage").value(4));

            // answers 객체를 누락한 제출 요청은 HTTP 400이다.
            mvc.perform(post("/notices/29/judgment").contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isBadRequest());
        } finally {
            // 현재 테스트가 끝나면 같은 스레드에 로그인 정보가 남지 않도록 정리한다.
            SecurityContextHolder.clearContext();
        }
    }
}
