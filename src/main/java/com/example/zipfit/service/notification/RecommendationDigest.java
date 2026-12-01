package com.example.zipfit.service.notification;

import com.example.zipfit.constant.JudgmentStatus;
import com.example.zipfit.dto.judgment.JudgmentSummary;
import com.example.zipfit.service.notification.RecommendationDeliveryStore.NoticeHistory;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriComponentsBuilder;

public record RecommendationDigest(List<JudgmentSummary> updates) {
    public static RecommendationDigest select(List<JudgmentSummary> judgments,
                                               Map<Long, NoticeHistory> candidates) {
        var updates = judgments.stream()
                .filter(notice -> {
                    var history = candidates.get(notice.noticeId());
                    return history != null && history.sentAt() == null && history.remindedAt() == null
                            && notice.status() != JudgmentStatus.INELIGIBLE;
                })
                .toList();
        return new RecommendationDigest(updates);
    }

    boolean isEmpty() {
        return updates.isEmpty();
    }

    public String subject() {
        return "[ZIPFIT] 맞춤 주거 공고 " + updates.size() + "건을 확인해 보세요";
    }

    public String format(URI frontendUrl) {
        var body = new StringBuilder("안녕하세요, ZIPFIT입니다.\n이번 추천 공고를 확인해 보세요.\n");
        appendSection(body, "신청 가능", updates.stream().filter(n -> n.status() == JudgmentStatus.ELIGIBLE).toList(), frontendUrl);
        appendSection(body, "확인 필요", updates.stream().filter(n -> n.status() == JudgmentStatus.NEEDS_REVIEW).toList(), frontendUrl);

        return body.append("\n최종 자격과 접수 일정은 공고 상세 페이지에서 확인해 주세요.\n").toString();
    }

    public String formatHtml(URI frontendUrl) {
        var body = new StringBuilder("""
                <!doctype html><html lang="ko"><body>
                <p>안녕하세요, ZIPFIT입니다.<br>이번 추천 공고를 확인해 보세요.</p>
                """);
        appendHtmlSection(body, "신청 가능", updates.stream().filter(n -> n.status() == JudgmentStatus.ELIGIBLE).toList(), frontendUrl);
        appendHtmlSection(body, "확인 필요", updates.stream().filter(n -> n.status() == JudgmentStatus.NEEDS_REVIEW).toList(), frontendUrl);
        return body.append("<p>최종 자격과 접수 일정은 공고 상세 페이지에서 확인해 주세요.</p></body></html>").toString();
    }

    private void appendHtmlSection(StringBuilder body, String heading, List<JudgmentSummary> notices, URI frontendUrl) {
        if (notices.isEmpty()) {
            return;
        }
        body.append("<h2>").append(heading).append("</h2><ul>");
        for (var notice : notices) {
            body.append("<li><strong>").append(HtmlUtils.htmlEscape(notice.title())).append("</strong><br>")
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
            body.append("- ").append(notice.title())
                    .append("\n  ").append(detailUrl(frontendUrl, notice.noticeId())).append('\n');
        }
    }

    private String detailUrl(URI frontendUrl, long noticeId) {
        return UriComponentsBuilder.fromUri(frontendUrl)
                .pathSegment("notices", Long.toString(noticeId)).build().toUriString();
    }
}
