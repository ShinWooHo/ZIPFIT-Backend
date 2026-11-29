package com.example.zipfit.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

// 예약 실행(@Scheduled)을 켜는 설정. zipfit.notice-schedule.enabled=true일 때만 켜짐.
// 기본은 꺼짐: 켜면 LH에서 PDF를 받고 클로드 추출 비용이 들기 때문에 서버 한 곳에서만 켠다.
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "zipfit.notice-schedule.enabled", havingValue = "true")
public class NoticeScheduleConfig {
}
