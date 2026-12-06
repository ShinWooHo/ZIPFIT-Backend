package com.example.zipfit.repository;

import com.example.zipfit.constant.NoticeExtractStatus;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class JudgmentRepository {
    private final JdbcClient jdbc;

    // 공고 번호 내림차순으로 목록에 표시하고, 나이는 모집공고일의 날짜를 기준으로 평가한다.
    // 서비스가 다루는 유형만 판정한다(공고 목록과 같은 조건. NoticeExtractRunner.TARGET_AIS_TYPES와 같아야 함).
    // SH 공고는 유형 코드가 비어 있어 IS NULL로 남긴다. 주소로 한 건을 여는 findNotice는 유형을 가리지 않는다.
    public List<NoticeSnapshot> findNotices() {
        return jdbc.sql("""
                SELECT notice_id, title, DATE(notice_date) AS notice_date, extract_status
                FROM notice
                WHERE ais_tp_cd IS NULL OR ais_tp_cd IN ('07', '10', '17', '26', '42', '48', '51')
                ORDER BY notice_id DESC
                """).query((rs, row) -> new NoticeSnapshot(
                rs.getLong("notice_id"), rs.getString("title"),
                rs.getObject("notice_date", LocalDate.class), toExtractStatus(rs.getString("extract_status"))
        )).list();
    }

    // 미검증 규칙이나 입력 매핑이 없는 규칙도 확인 필요로 다룰 수 있도록 읽는다.
    public List<Rule> findRules() {
        return jdbc.sql("""
                SELECT r.notice_id, r.segment, r.rank_no, r.field_code, f.input_code, r.household_size,
                       r.value_state, r.value_num, r.value_text, r.income_basis, r.addon_kind,
                       r.child_tier, r.verified_yn
                FROM eligibility_rule r
                LEFT JOIN rule_field f ON f.field_code = r.field_code
                WHERE r.notice_id IS NOT NULL
                ORDER BY r.notice_id, r.rule_id
                """).query((rs, row) -> new Rule(
                rs.getLong("notice_id"), rs.getString("segment"), rs.getObject("rank_no", Integer.class),
                rs.getString("field_code"), rs.getString("input_code"), rs.getObject("household_size", Integer.class),
                rs.getString("value_state"), rs.getBigDecimal("value_num"), rs.getString("value_text"),
                rs.getString("income_basis"), rs.getString("addon_kind"), rs.getObject("child_tier", Integer.class),
                rs.getBoolean("verified_yn")
        )).list();
    }

    // 16번은 주소의 공고 번호로 한 건을 찾고, 결과가 없으면 서비스가 404로 처리한다.
    public Optional<NoticeSnapshot> findNotice(long noticeId) {
        return jdbc.sql("""
                SELECT notice_id, title, DATE(notice_date) AS notice_date, extract_status
                FROM notice
                WHERE notice_id = :id
                """).param("id", noticeId).query((rs, row) -> new NoticeSnapshot(
                rs.getLong("notice_id"), rs.getString("title"),
                rs.getObject("notice_date", LocalDate.class), toExtractStatus(rs.getString("extract_status"))
        )).optional();
    }

    // 16번은 다른 공고의 답변이나 규칙을 섞지 않도록 같은 공고 번호로 범위를 제한한다.
    public List<Rule> findRules(long noticeId) {
        return jdbc.sql("""
                SELECT r.notice_id, r.segment, r.rank_no, r.field_code, f.input_code, r.household_size,
                       r.value_state, r.value_num, r.value_text, r.income_basis, r.addon_kind,
                       r.child_tier, r.verified_yn, f.label AS rule_label, i.unit, r.quote, r.quote_page
                FROM eligibility_rule r
                LEFT JOIN rule_field f ON f.field_code = r.field_code
                LEFT JOIN input_field i ON i.input_code = f.input_code
                WHERE r.notice_id = :id
                ORDER BY r.rule_id
                """).param("id", noticeId).query((rs, row) -> new Rule(
                rs.getLong("notice_id"), rs.getString("segment"), rs.getObject("rank_no", Integer.class),
                rs.getString("field_code"), rs.getString("input_code"), rs.getObject("household_size", Integer.class),
                rs.getString("value_state"), rs.getBigDecimal("value_num"), rs.getString("value_text"),
                rs.getString("income_basis"), rs.getString("addon_kind"), rs.getObject("child_tier", Integer.class),
                rs.getBoolean("verified_yn"),
                new RuleDisplay(rs.getString("rule_label"), rs.getString("unit"),
                        rs.getString("quote"), rs.getObject("quote_page", Integer.class))
        )).list();
    }

    // JDBC 조회 결과도 enum으로 변환한다. 기존 DB의 NULL은 미승인으로 판정할 수 있도록 유지한다.
    private static NoticeExtractStatus toExtractStatus(String status) {
        return status == null ? null : NoticeExtractStatus.valueOf(status);
    }

    public record NoticeSnapshot(long noticeId, String title, LocalDate noticeDate, NoticeExtractStatus extractStatus) {
    }

    // looserAmount: 맞벌이·자녀 가산을 받으면 올라가는 가장 높은 한도. 판정 직전에 BasicJudgment.selectRules가 채운다.
    // 기본 한도는 못 넘어도 이 한도 안이면 추가 정보(맞벌이 여부·자녀 수)에 따라 가능할 수 있어 확인 필요로 본다.
    public record Rule(long noticeId, String segment, Integer rank,
                       String fieldCode, String inputCode, Integer householdSize, String valueState,
                       BigDecimal amount, String text, String incomeBasis, String addonKind,
                       Integer childTier, boolean verified, @JsonIgnore RuleDisplay display,
                       @JsonIgnore BigDecimal looserAmount) {

        // DB에서 읽을 때는 아직 고르기 전이라 looserAmount가 없다.
        public Rule(long noticeId, String segment, Integer rank,
                    String fieldCode, String inputCode, Integer householdSize,
                    String valueState, BigDecimal amount, String text,
                    String incomeBasis, String addonKind, Integer childTier,
                    boolean verified, RuleDisplay display) {
            this(noticeId, segment, rank, fieldCode, inputCode, householdSize,
                    valueState, amount, text, incomeBasis, addonKind, childTier,
                    verified, display, null);
        }

        // 15번 목록은 화면용 원문과 라벨을 조회하지 않는다.
        public Rule(long noticeId, String segment, Integer rank,
                    String fieldCode, String inputCode, Integer householdSize, String valueState,
                    BigDecimal amount, String text, String incomeBasis, String addonKind,
                    Integer childTier, boolean verified) {
            this(noticeId, segment, rank, fieldCode, inputCode, householdSize, valueState,
                    amount, text, incomeBasis, addonKind, childTier, verified, null, null);
        }
    }

    // DB의 원문 근거와 표시 정보다. Rule을 모델에 직렬화할 때는 포함하지 않는다.
    public record RuleDisplay(String label, String unit, String quote, Integer quotePage) {}
}
