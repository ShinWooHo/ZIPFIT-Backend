package com.example.zipfit.repository;

import com.example.zipfit.constant.NoticeExtractStatus;
import com.example.zipfit.dto.notice.NoticeRuleResponseDto;
import com.example.zipfit.dto.notice.UpdateReviewRuleRequest;
import com.example.zipfit.service.NoticeExtraction;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import org.springframework.jdbc.support.KeyHolder;
import org.springframework.jdbc.support.GeneratedKeyHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
public class NoticeExtractRepository { // 추출 실행 기록과 자격 규칙 저장
    private final JdbcClient jdbcClient;

    // 현재 페이지의 공고만 조회하며, 같은 초에 기록된 실행은 실행 번호로 순서를 정한다.
    public Map<Long, ExtractionRunSummary> findLatestRuns(List<Long> noticeIds) {
        if (noticeIds.isEmpty()) {
            return Map.of();
        }
        return jdbcClient.sql("""
                SELECT r.notice_id, r.stage, r.model, r.result, r.created_at, r.failure_reason
                FROM extraction_run r
                WHERE r.notice_id IN (:noticeIds)
                  AND r.run_id = (
                      SELECT latest.run_id
                      FROM extraction_run latest
                      WHERE latest.notice_id = r.notice_id
                      ORDER BY latest.created_at DESC, latest.run_id DESC
                      LIMIT 1
                  )
                """).param("noticeIds", noticeIds).query((rs, rowNum) -> Map.entry(
                rs.getLong("notice_id"),
                mapRun(rs)
        )).list().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    // 재추출 이력을 보존하고, 같은 시각의 기록은 실행 번호가 큰 것부터 보여준다.
    public List<ExtractionRunSummary> findRuns(long noticeId) {
        return jdbcClient.sql("""
                SELECT stage, model, result, created_at, failure_reason
                FROM extraction_run
                WHERE notice_id = :noticeId
                ORDER BY created_at DESC, run_id DESC
                """).param("noticeId", noticeId).query((rs, rowNum) -> mapRun(rs)).list();
    }

    private static ExtractionRunSummary mapRun(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new ExtractionRunSummary(rs.getString("stage"), rs.getString("model"),
                rs.getString("result"), rs.getObject("created_at", LocalDateTime.class),
                rs.getString("failure_reason"));
    }

    public record ExtractionRunSummary(String stage, String model, String result,
                                       LocalDateTime createdAt, String failureReason) {}

    // 관리자 검수에는 검증에 실패한 조건과 표시 이름이 없는 조건도 포함한다.
    public List<ReviewRule> findReviewRules(long noticeId) {
        return jdbcClient.sql("""
                SELECT r.rule_id AS ruleId, r.segment, r.rank_no AS rankNo, r.field_code AS fieldCode,
                       f.label, i.unit, r.household_size AS householdSize, r.value_state AS valueState,
                       r.value_num AS valueNum, r.value_text AS valueText, r.income_basis AS incomeBasis,
                       r.addon_kind AS addonKind, r.child_tier AS childTier, r.quote,
                       r.quote_page AS quotePage, r.verified_yn AS verified
                FROM eligibility_rule r
                LEFT JOIN rule_field f ON f.field_code = r.field_code
                LEFT JOIN input_field i ON i.input_code = f.input_code
                WHERE r.notice_id = :noticeId
                ORDER BY r.rule_id
                """).param("noticeId", noticeId).query(ReviewRule.class).list();
    }

    public record ReviewRule(long ruleId, String segment, Integer rankNo, String fieldCode,
                             String label, String unit, Integer householdSize, String valueState,
                             BigDecimal valueNum, String valueText, String incomeBasis, String addonKind,
                             Integer childTier, String quote, Integer quotePage, Boolean verified) {}

    public List<ReviewHistory> findReviewHistory(long noticeId) {
        return jdbcClient.sql("""
                SELECT l.review_id AS reviewId, l.notice_id AS noticeId, l.rule_id AS ruleId,
                       l.admin_id AS adminId, u.name AS adminName,
                       l.before_value AS beforeValue, l.after_value AS afterValue,
                       l.result_status AS resultStatus, l.reviewed_at AS reviewedAt
                FROM review_log l
                LEFT JOIN users u ON u.user_id = l.admin_id
                WHERE l.notice_id = :noticeId
                ORDER BY l.reviewed_at DESC, l.review_id DESC
                """).param("noticeId", noticeId).query(ReviewHistory.class).list();
    }

    public record ReviewHistory(long reviewId, long noticeId, Long ruleId, Long adminId, String adminName,
                                String beforeValue, String afterValue, String resultStatus,
                                LocalDateTime reviewedAt) {}

    public List<AllReviewHistory> findAllReviewHistory() {
        return jdbcClient.sql("""
                SELECT l.review_id AS reviewId, l.notice_id AS noticeId, n.title AS noticeTitle,
                       l.rule_id AS ruleId, l.admin_id AS adminId, u.name AS adminName,
                       l.before_value AS beforeValue, l.after_value AS afterValue,
                       l.result_status AS resultStatus, l.reviewed_at AS reviewedAt
                FROM review_log l
                LEFT JOIN notice n ON n.notice_id = l.notice_id
                LEFT JOIN users u ON u.user_id = l.admin_id
                ORDER BY l.reviewed_at DESC, l.review_id DESC
                """).query(AllReviewHistory.class).list();
    }

    public record AllReviewHistory(long reviewId, long noticeId, String noticeTitle, Long ruleId, Long adminId,
                                   String adminName, String beforeValue, String afterValue, String resultStatus,
                                   LocalDateTime reviewedAt) {}

    public Optional<Long> lockReviewRule(long ruleId) {
        return jdbcClient.sql("""
                SELECT n.notice_id
                FROM notice n
                WHERE n.notice_id = (SELECT r.notice_id FROM eligibility_rule r WHERE r.rule_id = :ruleId)
                  AND n.extract_status = :status
                FOR UPDATE
                """)
                .param("ruleId", ruleId)
                .param("status", NoticeExtractStatus.REVIEW_REQUIRED.name())
                .query(Long.class).optional();
    }

    public Map<String, Object> findReviewRuleValues(long ruleId) {
        return jdbcClient.sql("""
                SELECT segment, rank_no AS rankNo, field_code AS fieldCode,
                       household_size AS householdSize, value_state AS valueState,
                       value_num AS valueNum, value_text AS valueText, income_basis AS incomeBasis,
                       addon_kind AS addonKind, child_tier AS childTier, quote, quote_page AS quotePage,
                       verified_yn AS verified
                FROM eligibility_rule
                WHERE rule_id = :ruleId
                FOR UPDATE
                """)
                .param("ruleId", ruleId)
                .query().singleRow();
    }

    public void insertReviewLog(long noticeId, Long ruleId, long adminId,
                                String beforeValue, String afterValue, String resultStatus) {
        jdbcClient.sql("""
                INSERT INTO review_log
                    (notice_id, rule_id, admin_id, before_value, after_value, result_status, reviewed_at)
                VALUES (:noticeId, :ruleId, :adminId, :beforeValue, :afterValue, :resultStatus, NOW())
                """)
                .param("noticeId", noticeId)
                .param("ruleId", ruleId, java.sql.Types.BIGINT)
                .param("adminId", adminId)
                .param("beforeValue", beforeValue)
                .param("afterValue", afterValue)
                .param("resultStatus", resultStatus)
                .update();
    }

    public boolean lockNoticeForReview(long noticeId) {
        return jdbcClient.sql("""
                SELECT notice_id FROM notice
                WHERE notice_id = :noticeId AND extract_status = :status
                FOR UPDATE
                """)
                .param("noticeId", noticeId)
                .param("status", NoticeExtractStatus.REVIEW_REQUIRED.name())
                .query(Long.class).optional().isPresent();
    }

    // SH 공고인지 (SH는 추출 검증을 통과해도 항상 관리자 검수를 거친다)
    public boolean isShNotice(long noticeId) {
        return jdbcClient.sql("SELECT EXISTS (SELECT 1 FROM notice WHERE notice_id = :noticeId AND source = 'SH')")
                .param("noticeId", noticeId)
                .query(Boolean.class).single();
    }

    public java.util.Optional<String> findShDetailsDraft(long noticeId) {
        return jdbcClient.sql("""
                SELECT sh_details_draft FROM notice
                WHERE notice_id = :id AND source = 'SH' AND sh_details_draft IS NOT NULL
                """).param("id", noticeId).query(String.class).optional();
    }

    public boolean lockShNoticeForExtraction(long noticeId) {
        return jdbcClient.sql("""
                SELECT notice_id FROM notice
                WHERE notice_id = :id AND source = 'SH' AND extract_status IN ('PENDING', 'REVIEW_REQUIRED')
                FOR UPDATE
                """).param("id", noticeId).query(Long.class).optional().isPresent();
    }

    public void saveShDetailsDraft(long noticeId, String draft) {
        jdbcClient.sql("""
                UPDATE notice SET sh_details_draft = :draft WHERE notice_id = :id AND source = 'SH'
                """).param("id", noticeId).param("draft", draft).update();
    }

    public void saveReviewedShDetails(long noticeId, LocalDateTime start, LocalDateTime end, String region,
                                      java.util.List<com.example.zipfit.dto.notice.ShNoticeDetails.Supply> supplies) {
        jdbcClient.sql("""
                UPDATE notice SET apply_start_date = :start, apply_end_date = :end,
                    close_date = :end, region = COALESCE(:region, region),
                    status = CASE
                        WHEN :end IS NULL THEN status
                        WHEN :end < :now THEN '접수마감'
                        WHEN :start <= :now THEN '접수중'
                        ELSE '공고중'
                    END
                WHERE notice_id = :id AND source = 'SH'
                """).param("id", noticeId).param("start", start).param("end", end)
                .param("now", LocalDateTime.now(java.time.ZoneId.of("Asia/Seoul")))
                .param("region", region.isBlank() || region.length() > 50 ? null : region)
                .update();
        jdbcClient.sql("DELETE FROM supply_unit WHERE notice_id = :id").param("id", noticeId).update();
        for (var supply : supplies) {
            jdbcClient.sql("""
                    INSERT INTO supply_unit (notice_id, sbd_lgo_nm, location, house_type, supply_count)
                    VALUES (:id, :name, :location, :type, :count)
                    """).param("id", noticeId).param("name", supply.complexName())
                    .param("location", supply.location()).param("type", supply.houseType())
                    .param("count", supply.supplyCount()).update();
        }
    }

    public boolean hasRules(long noticeId) {
        return jdbcClient.sql("SELECT EXISTS (SELECT 1 FROM eligibility_rule WHERE notice_id = :noticeId)")
                .param("noticeId", noticeId)
                .query(Boolean.class).single();
    }

    public void verifyReviewedRules(long noticeId) {
        jdbcClient.sql("""
                UPDATE eligibility_rule r
                JOIN rule_field f ON f.field_code = r.field_code
                SET r.verified_yn = TRUE
                WHERE r.notice_id = :noticeId
                  AND r.value_state = 'VALUE'
                  AND (r.value_num IS NOT NULL OR NULLIF(TRIM(r.value_text), '') IS NOT NULL)
                """)
                .param("noticeId", noticeId)
                .update();
    }

    public void approveReviewedNotice(long noticeId) {
        jdbcClient.sql("""
                UPDATE notice
                SET extract_status = :approved, updated_at = NOW()
                WHERE notice_id = :noticeId AND extract_status = :reviewRequired
                """)
                .param("noticeId", noticeId)
                .param("approved", NoticeExtractStatus.APPROVED.name())
                .param("reviewRequired", NoticeExtractStatus.REVIEW_REQUIRED.name())
                .update();
    }

    public Optional<String> findRuleFieldCode(String fieldCode) {
        return jdbcClient.sql("SELECT field_code FROM rule_field WHERE field_code = :fieldCode")
                .param("fieldCode", fieldCode)
                .query(String.class).optional();
    }

    public java.util.Set<String> findRuleFieldCodes() {
        return jdbcClient.sql("SELECT field_code FROM rule_field").query(String.class).set();
    }

    public void updateReviewRule(long ruleId, String fieldCode, UpdateReviewRuleRequest request) {
        reviewRuleParams(jdbcClient.sql("""
                UPDATE eligibility_rule
                SET segment = :segment, rank_no = :rankNo, field_code = :fieldCode,
                    household_size = :householdSize, value_state = :valueState,
                    value_num = :valueNum, value_text = :valueText, income_basis = :incomeBasis,
                    addon_kind = :addonKind, child_tier = :childTier, quote = :quote,
                    quote_page = :quotePage, verified_yn = FALSE
                WHERE rule_id = :ruleId
                """), fieldCode, request)
                .param("ruleId", ruleId)
                .update();
    }

    public long insertReviewRule(long noticeId, String fieldCode, UpdateReviewRuleRequest request) {
        var keyHolder = new GeneratedKeyHolder();
        reviewRuleParams(jdbcClient.sql("""
                INSERT INTO eligibility_rule
                    (notice_id, segment, rank_no, field_code, household_size, value_state,
                     value_num, value_text, income_basis, addon_kind, child_tier, quote, quote_page, verified_yn)
                VALUES (:noticeId, :segment, :rankNo, :fieldCode, :householdSize, :valueState,
                        :valueNum, :valueText, :incomeBasis, :addonKind, :childTier, :quote, :quotePage, FALSE)
                """), fieldCode, request)
                .param("noticeId", noticeId)
                .update(keyHolder);
        return keyHolder.getKey().longValue();
    }

    private JdbcClient.StatementSpec reviewRuleParams(
            JdbcClient.StatementSpec statement, String fieldCode, UpdateReviewRuleRequest request) {
        return statement
                .param("segment", request.segment())
                .param("rankNo", request.rankNo())
                .param("fieldCode", fieldCode)
                .param("householdSize", request.householdSize())
                .param("valueState", request.valueState().name())
                .param("valueNum", request.valueNum())
                .param("valueText", request.valueText())
                .param("incomeBasis", request.incomeBasis())
                .param("addonKind", request.addonKind())
                .param("childTier", request.childTier())
                .param("quote", request.quote())
                .param("quotePage", request.quotePage());
    }

    public long insertRun(long noticeId, String model, String stage, String result,
                          Integer inputTokens, Integer outputTokens, String failureReason) {
        KeyHolder keyHolder = new GeneratedKeyHolder(); // DB가 만든 run_id를 받을 그릇
        jdbcClient.sql("""
                INSERT INTO extraction_run
                    (notice_id, model, stage, result, input_tokens, output_tokens, created_at, failure_reason)
                VALUES (:noticeId, :model, :stage, :result, :inputTokens, :outputTokens, NOW(), :failureReason)
                """)
                .param("noticeId", noticeId)
                .param("model", model)
                .param("stage", stage)
                .param("result", result)
                .param("inputTokens", inputTokens)
                .param("outputTokens", outputTokens)
                .param("failureReason", failureReason)
                .update(keyHolder);
        return keyHolder.getKey().longValue();
    }

    public void insertRule(long noticeId, long runId, NoticeExtraction.Rule rule,
                           String segment, BigDecimal valueNum, String addonKind, boolean verified) {
        jdbcClient.sql("""
                INSERT INTO eligibility_rule
                    (notice_id, run_id, segment, rank_no, field_code, household_size,
                     value_state, value_num, value_text, income_basis, addon_kind, child_tier,
                     quote, quote_page, verified_yn)
                VALUES (:noticeId, :runId, :segment, :rankNo, :fieldCode, :householdSize,
                        :valueState, :valueNum, :valueText, :incomeBasis, :addonKind, :childTier,
                        :quote, :quotePage, :verified)
                """)
                .param("noticeId", noticeId)
                .param("runId", runId)
                .param("segment", cut(segment, 50)) // 쪼갠 계층 하나
                .param("rankNo", rule.rankNo())
                .param("fieldCode", rule.fieldCode())
                .param("householdSize", rule.householdSize())
                .param("valueState", rule.valueState())
                .param("valueNum", valueNum) // 원 단위로 바꾼 값
                .param("valueText", cut(rule.text(), 200))
                .param("incomeBasis", cut(rule.incomeBasis(), 50))
                .param("addonKind", addonKind) // 맞벌이 기준 줄이면 DUAL_INCOME, 아니면 null
                .param("childTier", rule.childTier())
                .param("quote", rule.quote())
                .param("verified", verified) // 근거 문구가 원문에 있으면 TRUE
                .param("quotePage", rule.quotePage())
                .update();
    }

    // 모집공고일·신청 방법·추출 상태 갱신, 날짜와 신청 방법은 null이면 기존 값 유지
    public void updateNotice(long noticeId, LocalDateTime noticeDate, String applyMethod, String status) {
        jdbcClient.sql("""
                UPDATE notice
                SET notice_date = COALESCE(:noticeDate, notice_date),
                    apply_method = COALESCE(:applyMethod, apply_method),
                    extract_status = :status
                WHERE notice_id = :noticeId
                  AND NOT (COALESCE(source, '') = 'SH' AND COALESCE(extract_status, '') = 'APPROVED')
                """)
                .param("noticeDate", noticeDate)
                .param("applyMethod", applyMethod)
                .param("status", status)
                .param("noticeId", noticeId)
                .update();
    }

    // 다시 추출할 때 이전 규칙을 지움
    public void deleteRules(long noticeId) {
        jdbcClient.sql("DELETE FROM eligibility_rule WHERE notice_id = :noticeId")
                .param("noticeId", noticeId)
                .update();
    }

    // 공고 하나의 자격 조건을 추출한 순서대로 조회 (#9). 조건 이름은 rule_field에서 가져옴
    public List<NoticeRuleResponseDto> findRules(long noticeId) {
        return jdbcClient.sql("""
                SELECT r.rule_id, r.segment, r.rank_no, r.field_code, f.label, r.household_size, r.child_tier,
                       r.value_state, r.value_num, r.value_text, r.income_basis, r.addon_kind,
                       r.quote, r.quote_page, r.verified_yn
                FROM eligibility_rule r
                LEFT JOIN rule_field f ON f.field_code = r.field_code
                WHERE r.notice_id = :noticeId
                ORDER BY r.rule_id
                """)
                .param("noticeId", noticeId)
                .query((rs, row) -> {
                    String fieldCode = rs.getString("field_code");
                    String valueState = rs.getString("value_state");
                    BigDecimal valueNum = rs.getBigDecimal("value_num");
                    return new NoticeRuleResponseDto(
                            rs.getLong("rule_id"), rs.getString("segment"),
                            rs.getObject("rank_no", Integer.class), // 숫자 칸이 NULL이면 0이 아니라 null로 받음
                            fieldCode, rs.getString("label"),
                            rs.getObject("household_size", Integer.class),
                            rs.getObject("child_tier", Integer.class),
                            valueState, valueNum,
                            NoticeRuleResponseDto.unitOf(fieldCode, valueState, valueNum),
                            rs.getString("value_text"), rs.getString("income_basis"), rs.getString("addon_kind"),
                            rs.getString("quote"), rs.getObject("quote_page", Integer.class),
                            rs.getBoolean("verified_yn"));
                })
                .list();
    }

    // 칸 길이를 넘는 글자는 잘라서 저장이 통째로 실패하지 않게 함
    private static String cut(String text, int length) {
        return text == null || text.length() <= length ? text : text.substring(0, length);
    }
}
