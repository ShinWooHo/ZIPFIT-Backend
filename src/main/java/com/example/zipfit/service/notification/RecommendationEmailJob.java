package com.example.zipfit.service.notification;

import java.net.URI;
import java.time.LocalDateTime;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods = false)
@Profile("mail")
@EnableScheduling
@Slf4j
public class RecommendationEmailJob {
    private final RecommendationEmailDispatchService dispatch;
    private final SmtpRecommendationEmailSender sender;
    private final URI frontendUrl;

    public RecommendationEmailJob(
            RecommendationEmailDispatchService dispatch,
            SmtpRecommendationEmailSender sender,
            @Value("${zipfit.recommendation.frontend-url:}") URI frontendUrl
    ) {
        this.dispatch = dispatch;
        this.sender = sender;
        this.frontendUrl = frontendUrl;
    }

    @Scheduled(cron = "${zipfit.recommendation.cron}", zone = "Asia/Seoul")
    public void sendRecommendations() {
        if (!sender.isConfigured() || frontendUrl == null || frontendUrl.getHost() == null
                || !("https".equals(frontendUrl.getScheme()) || "http".equals(frontendUrl.getScheme()))
                || frontendUrl.getRawQuery() != null || frontendUrl.getRawFragment() != null
                || frontendUrl.getRawUserInfo() != null) {
            log.warn("추천 메일 배치를 건너뜁니다. SMTP와 프론트엔드 주소 설정을 확인하세요.");
            return;
        }

        int failures = dispatch.sendRecommendations(frontendUrl, LocalDateTime.now(RecommendationEmailDispatchService.SEOUL));
        if (failures > 0) {
            log.warn("추천 메일 배치에서 {}건의 처리 실패가 발생했습니다.", failures);
        }
    }
}
