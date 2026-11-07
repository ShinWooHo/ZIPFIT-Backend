package com.example.zipfit.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 보안 설정 (Spring Security)
 * 비밀번호 암호화 방식(BCrypt) 등록
 * 어떤 주소를 로그인 없이 허용할지 지정
 */
@Configuration
public class SecurityConfig {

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
                // 로그인(세션) 기능을 만들 때 다시 켜야 함. 지금은 회원가입 테스트를 위해 끔
                .csrf(AbstractHttpConfigurer::disable)
                // WebConfig의 CORS 설정(프론트 5173 허용)을 Security에서도 사용
                .cors(Customizer.withDefaults())
                // 로그인 없이 허용: 인증 (회원가입 등), 헬스 체크, 오류 응답
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/auth/**", "/api/health", "/error").permitAll()
                        // 그 밖에 모든 주소 로그인 필요
                        .anyRequest().authenticated());
        return http.build();
    }
}
