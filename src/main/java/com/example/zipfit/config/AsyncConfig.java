package com.example.zipfit.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

// @Async를 켜는 설정. SH 공고문을 등록 뒤 AI 추출처럼 오래 걸리는 일을 요청과 따로 돌림.
// 스레드는 Spring boot가 만들어 주는 기본 작업 스레드(applicationTaskExcutor)를 쓴다.
@Configuration
@EnableAsync
public class AsyncConfig {
}
