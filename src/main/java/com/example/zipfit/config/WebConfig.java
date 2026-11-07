package com.example.zipfit.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 웹 설정 (CORS)
 * 프론트(Vue, 5173포트)와 백엔드(Spring, 8080포트) 주소가 다름.
 * 브라우저가 기존적으로 요청을 막음(CORS) 프론트 주소를 허용
 * SecurityConfig의 cors()에서 설정 사용
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        // 백엔드의 모든 주소(/auth, /api 등)에 이 규칙 적용
        registry.addMapping("/**")
                // 허용할 프론트엔드 주소, 배포 시 배포 주소 추가
                .allowedOrigins("http://localhost:5173")
                // 허용할 요청 방식
                .allowedMethods("GET", "POST", "PUT", "DELETE", "PATCH")
                // 쿠키(로그인 세션)를 같이 주고받도록 허용
                .allowCredentials(true);
    }
}