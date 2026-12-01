package com.example.zipfit.service.notification;

import com.example.zipfit.constant.JudgmentStatus;
import com.example.zipfit.dto.judgment.JudgmentSummary;
import com.example.zipfit.service.notification.RecommendationDeliveryStore.NoticeHistory;
import java.net.URI;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriComponentsBuilder;

public record RecommendationDigest(List<JudgmentSummary> updates, List<JudgmentSummary> reminders, Set<Long> upgradedNoticeIds) {
    private static final int REMINDER_DAYS = 7;

    public static RecommendationDigest select(List<JudgmentSummary> judgments,
                                              Map<Long, NoticeHistory> candidates, LocalDate today) {
        List<JudgmentSummary> updates = new ArrayList<>();
        List<JudgmentSummary> reminders = new ArrayList<>();
        Set<Long> upgradedNoticeIds = new HashSet<>();
        for (var notice : judgments) {
            var history = candidates.get(notice.noticeId());
            if (history == null || notice.status() == JudgmentStatus.INELIGIBLE) {
                continue;
            }
            boolean eligible = notice.status() == JudgmentStatus.ELIGIBLE;
            boolean upgraded = eligible && history.status() == JudgmentStatus.NEEDS_REVIEW;
            if (history.sentAt() == null || upgraded) {
                updates.add(notice);
                if (upgraded) {
                    upgradedNoticeIds.add(notice.noticeId());
                }
            } else if (eligible && history.remindedAt() == null
                    && !today.isBefore(history.sentAt().toLocalDate().plusDays(REMINDER_DAYS))) {
                reminders.add(notice);
            }
        }

        return new RecommendationDigest(List.copyOf(updates), List.copyOf(reminders), Set.copyOf(upgradedNoticeIds));
    }

    boolean isEmpty() {
        return updates.isEmpty() && reminders.isEmpty();
    }

    public String subject() {
        int count = updates.size() + reminders.size();
        if (updates.isEmpty()) {
            return "[ZIPFIT] 다시 확인할 주거 공고 " + count + "건";
        }
        return "[ZIPFIT] 맞춤 주거 공고 " + count + "건을 확인해 보세요";
    }

    public String format(URI frontendUrl) {
        var body = new StringBuilder("안녕하세요, ZIPFIT입니다.\n이번 추천 공고를 확인해 보세요.\n");
        appendSection(body, "신청 가능", updates.stream().filter(n -> n.status() == JudgmentStatus.ELIGIBLE).toList(), frontendUrl);
        appendSection(body, "확인 필요", updates.stream().filter(n -> n.status() == JudgmentStatus.NEEDS_REVIEW).toList(), frontendUrl);
        appendSection(body, "다시 확인할 공고", reminders, frontendUrl);

        return body.append("\n최종 자격과 접수 일정은 공고 상세 페이지에서 확인해 주세요.\n").toString();
    }

    public String formatHtml(URI frontendUrl) {
        var body = new StringBuilder("""
                <!doctype html><html lang="ko"><body>
                <p>안녕하세요, ZIPFIT입니다.<br>이번 추천 공고를 확인해 보세요.</p>
                """);
        appendHtmlSection(body, "신청 가능", updates.stream().filter(n -> n.status() == JudgmentStatus.ELIGIBLE).toList(), frontendUrl);
        appendHtmlSection(body, "확인 필요", updates.stream().filter(n -> n.status() == JudgmentStatus.NEEDS_REVIEW).toList(), frontendUrl);
        appendHtmlSection(body, "다시 확인할 공고", reminders, frontendUrl);
        return body.append("<p>최종 자격과 접수 일정은 공고 상세 페이지에서 확인해 주세요.</p></body></html>").toString();
    }

    private void appendHtmlSection(StringBuilder body, String heading, List<JudgmentSummary> notices, URI frontendUrl) {
        if (notices.isEmpty()) {
            return;
        }
        body.append("<h2>").append(heading).append("</h2><ul>");
        for (var notice : notices) {
            body.append("<li><strong>").append(HtmlUtils.htmlEscape(noticeLabel(notice))).append("</strong><br>")
                    .append("<a href=\"").append(HtmlUtils.htmlEscape(detailUrl(frontendUrl, notice.noticeId())))
                    .append("\">공고 상세 보기</a></li>");
        }
        body.append("</ul>");
    }

    private void appendSection(StringBuilder body, String heading, List<JudgmentSummary> notices, URI frontendUrl) {
        if (notices.isEmpty()) {
            return;
        }
        body.append("\n[").append(heading).append("]\n");
        for (var notice : notices) {
            body.append("- ").append(noticeLabel(notice))
                    .append("\n  ").append(detailUrl(frontendUrl, notice.noticeId())).append('\n');
        }
    }

    private String noticeLabel(JudgmentSummary notice) {
        if (upgradedNoticeIds.contains(notice.noticeId())) {
            return notice.title() + " (확인 필요 → 신청 가능)";
        }
        return notice.title();
    }

    private String detailUrl(URI frontendUrl, long noticeId) {
        return UriComponentsBuilder.fromUri(frontendUrl)
                .pathSegment("notices", Long.toString(noticeId)).build().toUriString();
    }
}
