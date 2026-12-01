package com.example.zipfit.controller;

import com.example.zipfit.constant.JudgmentStatus;
import com.example.zipfit.constant.RecommendationMailTestScenario;
import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.dto.judgment.JudgmentSummary;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.NoticeRepository;
import com.example.zipfit.repository.UserRepository;
import com.example.zipfit.service.UserService;
import com.example.zipfit.service.notification.RecommendationDeliveryStore.NoticeHistory;
import com.example.zipfit.service.notification.RecommendationDigest;
import com.example.zipfit.service.notification.SmtpRecommendationEmailSender;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("dev")
@RequiredArgsConstructor
public class RecommendationMailTestController {
    private final UserService settings;
    private final UserRepository users;
    private final NoticeRepository notices;
    private final SmtpRecommendationEmailSender sender;

    @Value("${zipfit.recommendation.frontend-url:}")
    private String frontendUrl;

    @PostMapping("/users/me/notification-settings/recommendation/test-email")
    public ApiResponse<Void> sendTestEmail(
            @AuthenticationPrincipal(expression = "userId") Long userId,
            @RequestParam(name = "scenario", defaultValue = "FIRST") RecommendationMailTestScenario scenario,
            @RequestParam(name = "count", defaultValue = "12") @Min(1) @Max(30) int count,
            HttpServletRequest request
    ) {
        String remote = request.getRemoteAddr();
        if (!"127.0.0.1".equals(remote) && !"::1".equals(remote) && !"0:0:0:0:0:0:0:1".equals(remote)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (!Boolean.TRUE.equals(settings.getNotificationSetting(userId).recommendYn())) {
            throw new BusinessException(ErrorCode.RECOMMENDATION_NOT_ALLOWED);
        }
        if (!sender.isConfigured()) {
            throw new BusinessException(ErrorCode.TEST_MAIL_NOT_CONFIGURED);
        }
        var user = users.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        var sample = notices.findAll(PageRequest.of(0, count, Sort.by(Sort.Direction.DESC, "id"))).getContent();
        if (sample.isEmpty()) {
            throw new BusinessException(ErrorCode.NOTICE_NOT_FOUND);
        }

        var now = LocalDateTime.now(ZoneId.of("Asia/Seoul"));
        var judgments = new ArrayList<JudgmentSummary>();
        var candidates = new HashMap<Long, NoticeHistory>();
        for (int index = 0; index < sample.size(); index++) {
            var notice = sample.get(index);
            long id = notice.getId();
            var status = index % 2 == 0 ? JudgmentStatus.ELIGIBLE : JudgmentStatus.NEEDS_REVIEW;
            judgments.add(new JudgmentSummary(id, notice.getTitle(), status));
            var deadline = notice.getApplyEndDate() != null ? notice.getApplyEndDate() : notice.getCloseDate();
            var history = switch (scenario) {
                case FIRST -> new NoticeHistory(id, null, null, null, deadline);
                case CHANGE -> index % 2 == 0
                        ? new NoticeHistory(id, JudgmentStatus.NEEDS_REVIEW, now.minusDays(1), null, deadline)
                        : new NoticeHistory(id, null, null, null, deadline);
                case REMINDER -> new NoticeHistory(id, status, now.minusDays(7), null, deadline);
            };
            candidates.put(id, history);
        }

        var digest = RecommendationDigest.select(judgments, candidates);
        var baseUrl = URI.create(frontendUrl.isBlank() ? "http://localhost:5173" : frontendUrl);
        if (!sender.sendMessage(user.getEmail(), digest.subject(), digest.format(baseUrl), digest.formatHtml(baseUrl))) {
            throw new BusinessException(ErrorCode.TEST_MAIL_SEND_FAILED);
        }
        return ApiResponse.success(SuccessCode.RECOMMENDATION_TEST_MAIL_ACCEPTED, null);
    }
}
