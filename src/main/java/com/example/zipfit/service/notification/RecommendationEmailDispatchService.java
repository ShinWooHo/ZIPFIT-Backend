package com.example.zipfit.service.notification;

import com.example.zipfit.repository.NotificationSettingRepository;
import com.example.zipfit.service.JudgmentService;
import java.net.URI;
import java.time.LocalDateTime;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile("mail")
@RequiredArgsConstructor
@Slf4j
public class RecommendationEmailDispatchService {
    static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private final NotificationSettingRepository settings;
    private final JudgmentService judgments;
    private final SmtpRecommendationEmailSender sender;
    private final RecommendationDeliveryStore deliveries;

    public int sendRecommendations(URI frontendUrl, LocalDateTime now) {
        int failures = 0;
        for (var member : settings.findRecommendationSubscribers()) {
            try {
                if (sendForMember(member.getUserId(), member.getEmail(), frontendUrl, now) == Outcome.FAILED) {
                    failures++;
                }
            } catch (RuntimeException exception) {
                failures++;
                log.warn("추천 메일 처리 실패 (회원 {}, {})", member.getUserId(), exception.getClass().getSimpleName());
            }
        }
        return failures;
    }

    public Outcome sendForMember(long userId, String email, URI frontendUrl, LocalDateTime now) {
        var today = now.toLocalDate();
        var candidates = deliveries.findCandidates(userId, today);
        if (candidates.isEmpty()) {
            return Outcome.SKIPPED;
        }

        var results = judgments.findAll(userId);
        var digest = RecommendationDigest.select(results, candidates, today);
        if (digest.isEmpty() || !deliveries.reserve(userId, today)) {
            return Outcome.SKIPPED;
        }

        // A different worker may have sent these notices before this reservation succeeded.
        digest = RecommendationDigest.select(results, deliveries.findCandidates(userId, today), today);
        if (digest.isEmpty()) {
            deliveries.cancelReservation(userId);
            return Outcome.SKIPPED;
        }

        boolean sent = sender.sendMessage(email, digest.subject(), digest.format(frontendUrl), digest.formatHtml(frontendUrl));
        deliveries.recordResult(userId, sent, LocalDateTime.now(SEOUL), digest.updates(), digest.reminders());
        return sent ? Outcome.SENT : Outcome.FAILED;
    }
    public enum Outcome {
        SENT, SKIPPED, FAILED
    }
}
