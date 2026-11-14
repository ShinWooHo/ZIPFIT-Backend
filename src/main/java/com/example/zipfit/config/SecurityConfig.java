package com.example.zipfit.config;

import com.example.zipfit.jwt.JwtFilter;
import com.example.zipfit.jwt.SecurityErrorResponder;
import com.example.zipfit.jwt.SecurityPaths;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * 보안 설정 (Spring Security)
 * 비밀번호 암호화 방식(BCrypt) 등록
 * 어떤 주소를 로그인 없이 허용할지 지정
 */
@Configuration
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtFilter jwtFilter;
    private final SecurityErrorResponder securityErrorResponder;

    /**
     * 비밀번호 암호화
     * UserService에서 사용
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * 주소별 접근 규칙
     * 허용 목록에 없는 주소는 로그인 필요
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                // CSRF 방어 끔
                // 액세스 토큰은 쿠키가 아니라 Authorization 헤더로 보내서, 다른 사이트가 몰래 보낼 수 없음
                // 리프레시 토큰 쿠키는 SameSite=Lax + Path=/auth로 범위를 줄여 둚
                .csrf(AbstractHttpConfigurer::disable)
                // WebConfig의 CORS 설정(프론트 5173 허용)을 Security에서도 사용
                .cors(Customizer.withDefaults())
                // 세션을 만들지 않음 (로그인 상태는 서버가 아니라 토큰을 들고 다님)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Spring 기본 로그인 화면.팝업 끔 (우리는 /auth/login API 사용)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                // 401.403일 때 우리 응답 형식(ApiResponse)으로 답함
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(securityErrorResponder)
                        .accessDeniedHandler(securityErrorResponder))
                // 로그인 없이 허용: 인증 (회원가입 등), 헬스 체크, 오류 응답
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(SecurityPaths.PUBLIC).permitAll()
                        // 관리자 전용 API
                        .requestMatchers(SecurityPaths.ADMIN).hasRole("ADMIN")
                        // 그 밖에 모든 주소 로그인 필요
                        .anyRequest().authenticated())
                // 기본 로그인 필터보다 먼저 JWT 필터 실행
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
