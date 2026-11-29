package com.example.zipfit.jwt;

/**
 * 주소별 접근 규칙 목록 (한 곳에서만 관리)
 * SecurityConfig가 이 목록을 읽어서 permitALl / hasRole("ADMIN")을 정함
 * 주소를 열거나 막을 때는 SecurityConfig가 아니라 여기만 고치면 됨
 */
public final class SecurityPaths {

    /**
     * 로그인 없이 들어올 수 있는 주소.
     * /auth/** : 회원가입·이메일 확인·로그인·재발급·로그아웃 (리프레시 쿠키가 /auth로만 가서 묶어서 열어 둠
     */
    public static final String[] PUBLIC = {
            "/auth/**",
            "/api/health",
            "/error",
            "/common/**",
            "/regions",
    };

    /**
     * 관리자(ADMIN)만 들어올 수 있는 주소
     */
    public static final String[] ADMIN = {
            "/admin/**",
    };

    // 목록만 담는 클래스라 객체로 만들지 못하게 막음
    private SecurityPaths() {}
}
