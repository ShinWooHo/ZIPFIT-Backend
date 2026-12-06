package com.example.zipfit.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 41번 새 공고 알림에 필요한 조회와 발송 기록
 * 공고 · 상세 소재지 · 알림 설정 · 관심 조건 · 회원 표를 함께 읽어야 해서 SQL을 바로 씀(JdbcClient)
 * 병욱 추출 코드(NoticeExtractRepository)와 같은 방식
 * 관심 조건(notification_interest)은 표만 읽으므로 38~40번 API와 따로 움직여도 됨
 */
@Repository
@RequiredArgsConstructor // final 필드(jdbcClient)를 받는 생성자를 롬복이 만들어 줌 → 스프링이 넣어 줌
public class NewNoticeMailRepository {

    // SQL을 실행하는 스프링 도구. 이름 붙은 값(:since 같은)을 안전하게 넣어 줌
    private final JdbcClient jdbcClient;

    /**
     * 메일에 넣을 새 공고 한 건 (notice 표에서 필요한 칸만)
     */
    public record NewNotice(long noticeId, String source, String title,
                            String region, String locations, String supplyType, LocalDateTime applyStart,
                            LocalDateTime applyEnd, boolean correction) {

    }

    /**
     * 알림을 받을 회원 번호와 받을 메일 주소
     */
    public record Recipient(long userId, String address) {
    }

    /**
     * 회원이 고른 관심 지역 · 공급 유형 한 줄('ALL'은 전체)
     */
    public record Interest(long userId, String region, String supplyType) {
    }

    /**
     * since 이후 처음 수집된 공고 = '새 공고'
     * 빼는 것 (공고 목록 API와 같은 기준):
     * 토지(01) · 상가(22) 공고. SH 공고는 유형 코드가 비어 있어서(NULL) NULL은 포함
     * 접수마감 공고
     * 정정공고가 새로 나온 원공고 (정정공고 쪽만 알림)
     * 오래 전에 수집된 순서대로 정렬
     */
    public List<NewNotice> findNewNotices(LocalDateTime since) {
        return jdbcClient.sql("""
                          SELECT n.notice_id, n.source,
      n.title, n.region,
      (SELECT GROUP_CONCAT(DISTINCT su.location SEPARATOR ' ')
       FROM supply_unit su
       WHERE su.notice_id = n.notice_id AND su.location IS NOT NULL) AS locations,
      n.supply_type, n.apply_start_date,
      n.apply_end_date, n.is_correction 
                          FROM notice n
                          WHERE n.first_seen_at >= :since
                              AND (n.upp_ais_tp_cd IS NULL OR n.upp_ais_tp_cd NOT IN ('01', '22'))
                              AND (n.ais_tp_cd IS NULL OR n.ais_tp_cd IN ('07', '10', '17', '26', '42', '48', '51'))
                              AND (n.status IS NULL OR n.status <> '접수마감')
                              AND NOT EXISTS (SELECT 1 FROM notice c WHERE c.original_notice_id = n.notice_id)
                              ORDER BY n.first_seen_at, n.notice_id
        
      """)
                .param("since", since)
                // 표 한 줄(rs)을 NewNotice 하나로 바꿈
                .query((rs, rowNum) -> new NewNotice(
                        rs.getLong("notice_id"),
                        rs.getString("source"),
                        rs.getString("title"),
                        rs.getString("region"),
                        rs.getString("locations"),
                        rs.getString("supply_type"),
                        // 비어 있으면 null
                        rs.getObject("apply_start_date", LocalDateTime.class),
                        rs.getObject("apply_end_date", LocalDateTime.class),
                        rs.getBoolean("is_correction"))).list();
    }

    /**
     * 새 공고 알림을 받을 회원
     * 조건: 새 공고 알림을 켰고(new_notice_yn) + 알림에 동의했고(consent_at) + 이메일 채널
     * 받을 주소: 알림 설정의 주소(contact), 비어 있으면 가입 이메일
     */
    public List<Recipient> findRecipients() {
        return jdbcClient.sql("""
                          SELECT s.user_id, COALESCE(NULLIF(TRIM(s.contact), ''), u.email) AS address
                          FROM notification_setting s
                          JOIN users u ON u.user_id = s.user_id
                          WHERE s.new_notice_yn = TRUE
                          AND s.consent_at IS NOT NULL
                          AND (s.channel IS NULL OR s.channel = 'EMAIL')
                          ORDER BY s.user_id
        
      """)
                .query((rs, rowNum) -> new Recipient(rs.getLong("user_id"), rs.getString("address")))
                .list()
                .stream()
                .filter(r -> r.address() != null && !r.address().isBlank()).toList(); // 주소가 없으면 보낼 수 없음
    }

    /**
     * 모든 회원의 관심 조건. 회원별로 묶는 건 서비스
     */
    public List<Interest> findInterests() {
        return jdbcClient.sql("SELECT user_id, region, supply_type FROM notification_interest")
                .query((rs, rowNum) -> new Interest(
                        rs.getLong("user_id"),
                        rs.getString("region"),
                        rs.getString("supply_type"))).list();
    }

    /**
     * noticeIds 중에서 이 회원에게 이미 같은 종류(notiType)로 보낸 공고 번호
     * 서비스는 이 번호들을 빼고 보내서, 같은 공고를 두번 보내지 않음
     */
    public Set<Long> findSentNoticeIds(long userId, String notiType, List<Long> noticeIds) {
        if (noticeIds.isEmpty()) {
            return Set.of(); // IN()은 SQL 오류라 바로 돌려줌
        }
        return new HashSet<>(jdbcClient.sql("""
                                    SELECT notice_id 
                                    FROM notification_log
                                    WHERE user_id = :userId 
                                    AND noti_type = :notiType 
                                    AND notice_id IN (:noticeIds)

        """)
                .param("userId", userId)
                .param("notiType", notiType)
                .param("noticeIds", noticeIds)
                // 목록을 넣으면 IN (1, 2, 3)처럼 펼쳐 줌
                .query(Long.class)
                .list());
    }

    /**
     * 메일을 보낸 공고를 한 줄씩 기록(메일을 보낸 뒤에만 부름)
     * INSERT IGNORE: 같은 회원 · 공고 · 종류가 이미 있으면 (UNIQUE 키) 오류 대신 건너뜀
     */
    public void insertSentLogs(long userId, String notiType, List<Long> noticeIds, LocalDateTime sentAt) {
        for (Long noticeId : noticeIds) {
            jdbcClient.sql("""
              INSERT IGNORE 
              INTO notification_log (user_id, notice_id, noti_type, status, sent_at)
              VALUES (:userId, :noticeId, :notiType, 'SENT', :sentAt)
          """)
                    .param("userId", userId)
                    .param("noticeId", noticeId)
                    .param("notiType", notiType)
                    .param("sentAt", sentAt)
                    .update();
        }
    }
}
