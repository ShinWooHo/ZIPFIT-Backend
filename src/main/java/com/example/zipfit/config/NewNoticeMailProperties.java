package com.example.zipfit.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 41번 새 공고 알림 설정값 (application.yaml의 zipfit.new-notice-mail: 아래)
 * yaml의 lookback-hours처럼 '-'로 쓴 이름은 자바의 lookbackHours로 자동으로 맞춰 줌
 * ZipfitApplication의 @ConfigurationPropertiesScan이 찾아서 등록함 (JwtProperties와 같은 방식)
 * 실행 주기(cron)는 @Scheduled가 yaml 값을 바로 읽어서 여기엔 없음
 */
@ConfigurationProperties(prefix = "zipfit.new-notice-mail")
public record NewNoticeMailProperties(

        // true일 때만 정해진 시간마다 메일을 보냄. 메일 계정이 없는 팀원 PC에서 실수로 보내지 않게 기본은 false
        @DefaultValue("false") boolean enabled,

        // 최근 몇 시간 안에 처음 수집된 공고를 '새 공고'로 볼지
        @DefaultValue("24") int lookbackHours,

        // 메일 속 '자세히 보기' 링크의 앞부분 (프론트 주소)
        @DefaultValue("http://localhost:5173") String frontUrl
) {
}
