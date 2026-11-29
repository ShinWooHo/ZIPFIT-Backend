package com.example.zipfit.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 정해진 시간마다 도는 작업(@Scheduled)을 켜는 설정
 * 이게 없으면 @Scheduled를 붙여도 아무것도 실행되지 않음.
 * 지금은 41번 새 공고 알림만 쓰고, 공고 수집 · 추출 배치도 나중에 같은 방식으로 붙이면 됨
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
