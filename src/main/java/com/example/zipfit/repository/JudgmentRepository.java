package com.example.zipfit.repository;

import com.example.zipfit.constant.JudgmentStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class JudgmentRepository {
    // 이름 있는 파라미터로 조회 조건을 바인딩하고 SQL 결과를 Java 자료형으로 변환한다.
    private final JdbcClient jdbc;

    // 전체 공고를 최신 공고 번호부터 가져오고, 로그인 회원의 저장 결과만 공고별로 연결한다.
    // LEFT JOIN으로 저장 결과가 없는 공고도 유지한다. 모집공고일은 날짜 부분만 가져온다.
    public List<NoticeSnapshot> findNotices(long userId) {
        return jdbc.sql("""
                SELECT n.notice_id, n.title, DATE(n.notice_date) AS notice_date, n.extract_status,
                       j.status AS judgment_status, j.profile_version, j.rules_version
                FROM notice n
                LEFT JOIN notice_judgment j ON j.notice_id = n.notice_id AND j.user_id = :userId
                ORDER BY n.notice_id DESC
                """).param("userId", userId).query((rs, row) -> {
            // 최종 결과가 연결되지 않은 공고는 조회 결과의 상태가 NULL이다.
            String status = rs.getString("judgment_status");
            // 공고 정보, 최종 상태, 저장 당시의 두 버전을 하나의 조회 결과로 묶는다.
            return new NoticeSnapshot(
                    rs.getLong("notice_id"), rs.getString("title"),
                    rs.getObject("notice_date", LocalDate.class), rs.getString("extract_status"),
                    status == null ? null : JudgmentStatus.valueOf(status),
                    rs.getString("profile_version"), rs.getString("rules_version")
            );
        }).list();
    }

    // 공고에 연결된 전체 규칙을 읽는다. 미검증 규칙이나 입력 매핑이 없는 규칙도
    // 기본 판정에서 확인 필요로 처리할 수 있도록 포함한다.
    // 공고 번호와 규칙 번호로 정렬해 동일한 규칙의 버전 계산 순서를 유지한다.
    // JDBC 매퍼는 규칙 식별자와 적용 범위, 비교값, 검증 상태를 읽는다.
    public List<Rule> findRules() {
        return jdbc.sql("""
                SELECT r.*, f.input_code
                FROM eligibility_rule r
                LEFT JOIN rule_field f ON f.field_code = r.field_code
                WHERE r.notice_id IS NOT NULL
                ORDER BY r.notice_id, r.rule_id
                """).query((rs, row) -> new Rule(
                rs.getLong("notice_id"), rs.getLong("rule_id"), rs.getObject("run_id", Long.class),
                rs.getString("segment"), rs.getObject("rank_no", Integer.class),
                rs.getString("field_code"), rs.getString("input_code"), rs.getObject("household_size", Integer.class),
                rs.getString("value_state"), rs.getBigDecimal("value_num"), rs.getString("value_text"),
                rs.getString("income_basis"), rs.getString("addon_kind"), rs.getObject("child_tier", Integer.class),
                rs.getBoolean("verified_yn")
        )).list();
    }

    // 계정의 혼인 정보와 프로필 입력을 정해진 순서로 묶어 DB에서 SHA-256을 계산한다.
    // 금액은 DB에 저장된 암호문을 해시하며, 프로필이 없어도 계정이 있으면 버전을 계산한다.
    // 계정 자체가 없으면 null을 반환한다.
    public String findProfileVersion(long userId) {
        return jdbc.sql("""
                SELECT SHA2(JSON_ARRAY(u.user_id, u.marital_status, u.marriage_date,
                       p.birth_date, p.occupation_groups, p.homeless_self_yn, p.homeless_household_yn,
                       p.household_size, p.monthly_income, p.total_assets_self, p.total_assets_household,
                       p.car_value_self, p.car_value_household), 256)
                FROM users u LEFT JOIN user_profile p ON p.user_id = u.user_id
                WHERE u.user_id = :userId
                """).param("userId", userId).query(String.class).optional().orElse(null);
    }

    // 한 공고의 기본 판정 입력과 해당 회원의 저장 결과 재사용에 필요한 값을 담는다.
    public record NoticeSnapshot(long noticeId, String title, LocalDate noticeDate, String extractStatus,
                                 JudgmentStatus savedStatus, String profileVersion, String rulesVersion) {
    }

    // 한 규칙의 기본 판정 입력과 규칙 버전 비교에 사용하는 값을 담는다.
    public record Rule(long noticeId, long ruleId, Long runId, String segment, Integer rank,
                       String fieldCode, String inputCode, Integer householdSize, String valueState,
                       BigDecimal amount, String text, String incomeBasis, String addonKind,
                       Integer childTier, boolean verified) {
    }
}
