package com.example.zipfit.service.notification;

import com.example.zipfit.constant.JudgmentStatus;
import com.example.zipfit.dto.judgment.JudgmentSummary;
import com.example.zipfit.service.notification.RecommendationDeliveryStore.NoticeHistory;
import java.net.URI;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriComponentsBuilder;

public record RecommendationDigest(List<JudgmentSummary> updates, Map<Long, LocalDateTime> deadlines) {
    private static final DateTimeFormatter DEADLINE_FORMAT = DateTimeFormatter.ofPattern("MM.dd");
    private static final String REVIEW_HELP = "정보가 더 필요한 공고예요. 공고 상세에서 추가 질문에 답하면 결과를 볼 수 있어요.";
    private static final String FOOTER = "판정 결과는 참고용이에요. 최종 자격은 공고문과 공급 기관의 심사로 정해져요.";

    public static RecommendationDigest select(List<JudgmentSummary> judgments,
                                              Map<Long, NoticeHistory> candidates) {
        var updates = new ArrayList<JudgmentSummary>();
        var deadlines = new HashMap<Long, LocalDateTime>();
        for (var notice : judgments) {
            var history = candidates.get(notice.noticeId());
            if (history == null || history.sentAt() != null || history.remindedAt() != null
                    || notice.status() == JudgmentStatus.INELIGIBLE) {
                continue;
            }
            updates.add(notice);
            if (history.deadline() != null) {
                deadlines.put(notice.noticeId(), history.deadline());
            }
        }
        return new RecommendationDigest(List.copyOf(updates), Map.copyOf(deadlines));
    }

    boolean isEmpty() {
        return updates.isEmpty();
    }

    public String subject() {
        return "[ZIPFIT] 맞춤 주거 공고 " + updates.size() + "건을 확인해 보세요";
    }

    public String format(URI frontendUrl) {
        var body = new StringBuilder("ZIPFIT\n\n안녕하세요, ZIPFIT입니다.\n")
                .append(intro()).append('\n');
        appendTextSection(body, "신청 가능", JudgmentStatus.ELIGIBLE, frontendUrl);
        appendTextSection(body, "확인 필요", JudgmentStatus.NEEDS_REVIEW, frontendUrl);
        return body.append("\nZIPFIT에서 전체 공고 보기\n")
                .append(noticesUrl(frontendUrl).toUriString()).append("\n\n").append(FOOTER).append('\n').toString();
    }

    public String formatHtml(URI frontendUrl) {
        var body = new StringBuilder("""
                <!doctype html><html lang="ko"><body style="margin:0;background:#f6f5f8;">
                <div style="max-width:640px;margin:0 auto;padding:24px;background:#fff;font-family:Arial,sans-serif;font-size:14px;line-height:1.6;color:#252332;">
                <p style="margin:0 0 16px;color:#593ecf;font-weight:bold;">ZIPFIT</p>
                <p style="margin:0 0 18px;">안녕하세요, ZIPFIT입니다.<br>
                """).append(intro()).append("</p>");
        appendHtmlSection(body, "신청 가능", JudgmentStatus.ELIGIBLE, frontendUrl);
        appendHtmlSection(body, "확인 필요", JudgmentStatus.NEEDS_REVIEW, frontendUrl);
        return body.append("<p style=\"margin:20px 0;\"><a style=\"color:#593ecf;font-weight:bold;\" href=\"")
                .append(HtmlUtils.htmlEscape(noticesUrl(frontendUrl).toUriString()))
                .append("\">ZIPFIT에서 전체 공고 보기 →</a></p>")
                .append("<p style=\"margin:0;border-top:1px solid #eceaf1;padding-top:12px;font-size:12px;color:#615d70;\">")
                .append(FOOTER).append("</p></div></body></html>").toString();
    }

    private void appendHtmlSection(StringBuilder body, String heading, JudgmentStatus status, URI frontendUrl) {
        var notices = updates.stream().filter(notice -> notice.status() == status).toList();
        if (notices.isEmpty()) {
            return;
        }
        body.append("<h2 style=\"font-size:15px;margin:0 0 4px;\">")
                .append(heading).append(' ').append(notices.size()).append("건</h2>");
        if (status == JudgmentStatus.NEEDS_REVIEW) {
            body.append("<p style=\"margin:0 0 4px;font-size:13px;color:#615d70;\">")
                    .append(REVIEW_HELP).append("</p>");
        }
        body.append("<ol style=\"padding-left:22px;margin:0 0 18px;\">");
        for (var notice : notices) {
            body.append("<li style=\"margin:2px 0;\"><a style=\"color:#353044;text-decoration:underline;\" href=\"")
                    .append(HtmlUtils.htmlEscape(detailUrl(frontendUrl, notice.noticeId())))
                    .append("\">").append(HtmlUtils.htmlEscape(notice.title())).append("</a>");
            var deadline = deadlines.get(notice.noticeId());
            if (deadline != null) {
                body.append("<span style=\"font-size:12px;color:#615d70;\"> · ")
                        .append(deadline.format(DEADLINE_FORMAT)).append(" 마감</span>");
            }
            body.append("</li>");
        }
        body.append("</ol>");
    }

    private void appendTextSection(StringBuilder body, String heading, JudgmentStatus status, URI frontendUrl) {
        var notices = updates.stream().filter(notice -> notice.status() == status).toList();
        if (notices.isEmpty()) {
            return;
        }
        body.append("\n[").append(heading).append(' ').append(notices.size()).append("건]\n");
        if (status == JudgmentStatus.NEEDS_REVIEW) {
            body.append(REVIEW_HELP).append('\n');
        }
        int number = 1;
        for (var notice : notices) {
            body.append(number++).append(". ").append(notice.title());
            var deadline = deadlines.get(notice.noticeId());
            if (deadline != null) {
                body.append(" · ").append(deadline.format(DEADLINE_FORMAT)).append(" 마감");
            }
            body.append("\n   ").append(detailUrl(frontendUrl, notice.noticeId())).append('\n');
        }
    }

    private String intro() {
        return "저장하신 정보로 판정한 추천 공고 " + updates.size() + "건을 보내 드려요.";
    }

    private UriComponentsBuilder noticesUrl(URI frontendUrl) {
        return UriComponentsBuilder.fromUri(frontendUrl).pathSegment("notices");
    }

    private String detailUrl(URI frontendUrl, long noticeId) {
        return noticesUrl(frontendUrl).pathSegment(Long.toString(noticeId)).build().toUriString();
    }
}
