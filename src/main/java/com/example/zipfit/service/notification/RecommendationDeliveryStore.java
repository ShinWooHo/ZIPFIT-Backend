package com.example.zipfit.service.notification;

import com.example.zipfit.constant.JudgmentStatus;
import com.example.zipfit.dto.judgment.JudgmentSummary;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import com.example.zipfit.repository.NewNoticeMailRepository.Interest;
import com.example.zipfit.repository.NewNoticeMailRepository.NewNotice;
import com.example.zipfit.service.NewNoticeMailService;


@Repository
@Profile("mail")
@RequiredArgsConstructor
public class RecommendationDeliveryStore {
    private static final int DAILY_SEND_LIMIT = 3;
    private final JdbcClient jdbc;

    public Map<Long, NoticeHistory> findCandidates(long userId, LocalDate today) {
        // 관심 조건은 SQL 대신 41번 새 공고 메일과 같은 함수로 걸러요.
        List<Interest> interests = jdbc.sql("""
                SELECT user_id, region, supply_type FROM notification_interest WHERE user_id = :userId
                """).param("userId", userId)
                .query((rs, row) -> new Interest(rs.getLong("user_id"), rs.getString("region"), rs.getString("supply_type")))
                .list();

        return jdbc.sql("""
                SELECT n.notice_id, n.region, n.supply_type,
                       COALESCE(n.apply_end_date, n.close_date) AS deadline,
                       (SELECT GROUP_CONCAT(DISTINCT su.location SEPARATOR ' ')
                        FROM supply_unit su
                        WHERE su.notice_id = n.notice_id AND su.location IS NOT NULL) AS locations,
                       CASE WHEN e.sent_at IS NOT NULL THEN 'ELIGIBLE'
                            WHEN v.sent_at IS NOT NULL THEN 'NEEDS_REVIEW' END AS judgment_status,
                       COALESCE(e.sent_at, v.sent_at, l.sent_at) AS sent_at,
                       m.sent_at AS reminded_at
                FROM notice n
                LEFT JOIN notification_log l ON l.user_id = :userId AND l.notice_id = n.notice_id
                     AND l.noti_type = 'RECOMMENDATION' AND l.status = 'SENT'
                LEFT JOIN notification_log e ON e.user_id = :userId AND e.notice_id = n.notice_id
                     AND e.noti_type = 'REC_ELIGIBLE' AND e.status = 'SENT'
                LEFT JOIN notification_log v ON v.user_id = :userId AND v.notice_id = n.notice_id
                     AND v.noti_type = 'REC_NEEDS_REVIEW' AND v.status = 'SENT'
                LEFT JOIN notification_log m ON m.user_id = :userId AND m.notice_id = n.notice_id
                     AND m.noti_type = 'REC_REMINDER' AND m.status = 'SENT'
                WHERE n.extract_status = 'APPROVED'
                     AND (n.ais_tp_cd IS NULL OR n.ais_tp_cd IN ('07', '10', '17', '26', '42', '48', '51'))
                     AND (n.status IS NULL OR n.status <> '접수마감')
                     AND (n.apply_end_date IS NULL OR n.apply_end_date >= :today)
                     AND (n.close_date IS NULL OR n.close_date >= :today)
                """).param("userId", userId).param("today", today)
                .query((rs, row) -> new Candidate(
                        new NewNotice(rs.getLong("notice_id"), null, null, rs.getString("region"),
                                rs.getString("locations"), rs.getString("supply_type"), null, null, false),
                        new NoticeHistory(
                                rs.getLong("notice_id"),
                                rs.getString("judgment_status") == null ? null : JudgmentStatus.valueOf(rs.getString("judgment_status")),
                                rs.getObject("sent_at", LocalDateTime.class),
                                rs.getObject("reminded_at", LocalDateTime.class),
                                rs.getObject("deadline", LocalDateTime.class))))
                .list().stream()
                .filter(c -> NewNoticeMailService.matches(c.notice(), interests))
                .collect(Collectors.toMap(c -> c.history().noticeId(), Candidate::history));
    }

    private record Candidate(NewNotice notice, NoticeHistory history) {}

    @Transactional
    public boolean reserve(long userId, LocalDate today) {
        // Lock the setting row so two workers cannot book different dates for the same user at once.
        if (jdbc.sql("""
                SELECT user_id FROM notification_setting
                WHERE user_id = :userId AND recommend_yn = TRUE AND channel = 'EMAIL'
                FOR UPDATE
                """).param("userId", userId).query(Long.class).optional().isEmpty()) {
            return false;
        }

        boolean limitReachedOrSending = jdbc.sql("""
                SELECT COUNT(CASE WHEN status = 'SENDING' THEN 1 END) > 0
                    OR COUNT(CASE WHEN status = 'SENT' AND sent_at >= :today AND sent_at < :tomorrow
                                  THEN 1 END) >= :dailyLimit
                FROM notification_log
                WHERE user_id = :userId AND noti_type = 'REC_EMAIL_DIGEST'
                """).param("userId", userId).param("today", today)
                .param("tomorrow", today.plusDays(1)).param("dailyLimit", DAILY_SEND_LIMIT)
                .query(Boolean.class).single();
        if (limitReachedOrSending) {
            return false;
        }
        jdbc.sql("""
                INSERT INTO notification_log (user_id, notice_id, noti_type, status)
                VALUES (:userId, NULL, 'REC_EMAIL_DIGEST', 'SENDING')
                """).param("userId", userId).update();
        return true;
    }

    public void cancelReservation(long userId) {
        jdbc.sql("""
                UPDATE notification_log SET status = 'SKIPPED'
                WHERE user_id = :userId AND noti_type = 'REC_EMAIL_DIGEST' AND status = 'SENDING'
                """).param("userId", userId).update();
    }

    @Transactional
    public void recordResult(long userId, boolean sent,
                             LocalDateTime now, List<JudgmentSummary> updates) {
        jdbc.sql("""
                UPDATE notification_log
                SET status = :status, sent_at = :sentAt
                WHERE user_id = :userId AND noti_type = 'REC_EMAIL_DIGEST' AND status = 'SENDING'
                """).param("status", sent ? "SENT" : "FAILED")
                .param("sentAt", sent ? now : null, java.sql.Types.TIMESTAMP)
                .param("userId", userId).update();
        if (!sent) {
            return;
        }
        for (var notice : updates) {
            recordNotice(userId, notice.noticeId(), "REC_" + notice.status().name(), now);
        }
    }

    private void recordNotice(long userId, long noticeId, String type, LocalDateTime now) {
        jdbc.sql("""
                INSERT INTO notification_log (user_id, notice_id, noti_type, status, sent_at)
                VALUES (:userId, :noticeId, :type, 'SENT', :now)
                ON DUPLICATE KEY UPDATE status = 'SENT', sent_at = VALUES(sent_at)
                """).param("userId", userId).param("noticeId", noticeId)
                .param("type", type).param("now", now).update();
    }
    public record NoticeHistory(long noticeId, JudgmentStatus status, LocalDateTime sentAt,
                                LocalDateTime remindedAt, LocalDateTime deadline) {}
}
