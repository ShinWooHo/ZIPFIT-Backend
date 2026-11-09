package com.example.zipfit.security;

import com.example.zipfit.common.exception.ErrorCode;
import com.example.zipfit.common.response.ApiResponse;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Spring Security가 요청을 막을 때 우리 응답 형식(ApiResponse)으로 답하기
 * 401(로그인 안됨. 토큰 문제): AuthenticationEntryPoint
 * 403(로그인은 했지만 권한 없음, 예: USER가 관리자 API 호출): AccessDeniedHandler
 * 필터 단계라 GlobalExceptionHandler가 못 잡아서 여기서 직접 JSON을 씀
 */
@Component
@RequiredArgsConstructor
public class SecurityErrorResponder implements AuthenticationEntryPoint, AccessDeniedHandler {

    /**
     * Spring Boot가 만들어 둔 Jackson 3 변환기
     */
    private final JsonMapper jsonMapper;

    /**
     * 로그인이 필요한 주소인데 인증이 안 됐을 때
     */
    @Override
    public void commence(HttpServletRequest request,
                         HttpServletResponse response,
                         AuthenticationException authException) throws IOException {

        // JwtFilter가 적어 둔 이유가 있으면 그걸 쓰고, 없으면(토큰 자체가 없음) UNAUTHORIZED
        Object reason = request.getAttribute(JwtFilter.AUTH_ERROR_ATTRIBUTE);
        ErrorCode errorCode = (reason instanceof ErrorCode code) ? code : ErrorCode.UNAUTHORIZED;
        write(response, errorCode);
    }

    /**
     * 로그인은 됐지만 권한이 부족할 때
     */
    @Override
    public void handle(HttpServletRequest request,
                       HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException, ServletException {

        write(response, ErrorCode.FORBIDDEN);
    }

    private void write(HttpServletResponse response, ErrorCode errorCode) throws IOException {
        response.setStatus(errorCode.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        response.getWriter().write(jsonMapper.writeValueAsString(ApiResponse.fail(errorCode)));
    }
}
