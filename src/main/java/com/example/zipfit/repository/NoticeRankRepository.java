package com.example.zipfit.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class NoticeRankRepository { // 공고별 선정 순위 기준(notice_rank_rule) 저장·조회
    private final JdbcClient jdbcClient;

    // 순위 기준 한 줄. rankNo가 null이면 표시 줄(선착순, 기준 없음, 확인 필요)
    // segment는 계층·공급 대상 이름(청년, 신혼부부 등). null이면 모든 신청자
    public record RankRule(String complexName, String segment, BigDecimal areaFrom, BigDecimal areaBelow, Integer rankNo,
                           String kind, String regions, Integer minCount, String text,
                           String quote, Integer quotePage) {
    }

    // 조건 추출이 끝났고(APPROVED) 순위는 아직 뽑지 않은 LH 공고를 오래된순으로. 받아 둔 pdf가 있는 공고만
    // (pdf가 없으면 뽑을 수 없는데 매번 다시 잡혀 limit을 채운다).
    // 정정공고가 따로 올라온 원공고는 목록에서도 숨기므로 뽑지 않는다
    public List<Long> findNoticeIdsToExtract(List<String> aisTypes, int limit) {
        return jdbcClient.sql("""
                SELECT n.notice_id
                FROM notice n
                WHERE n.source = 'LH' AND n.ais_tp_cd IN (:aisTypes) AND n.extract_status = 'APPROVED'
                  AND NOT EXISTS (SELECT 1 FROM notice_rank_rule r WHERE r.notice_id = n.notice_id)
                  AND EXISTS (SELECT 1 FROM notice_file f WHERE f.notice_id = n.notice_id
                              AND f.file_role LIKE '%공고문(PDF)' AND f.server_path IS NOT NULL)
                  AND n.notice_id NOT IN (SELECT c.original_notice_id FROM notice c
                                          WHERE c.original_notice_id IS NOT NULL)
                ORDER BY n.notice_id
                LIMIT :limit
                """)
                .param("aisTypes", aisTypes)
                .param("limit", limit)
                .query(Long.class).list();
    }

    // 공고 하나의 순위 기준을 통째로 바꿈. 다시 뽑아도 줄이 쌓이지 않게 지우고 넣는다
    @Transactional
    public void replace(long noticeId, String model, List<RankRule> rules) {
        jdbcClient.sql("DELETE FROM notice_rank_rule WHERE notice_id = :noticeId")
                .param("noticeId", noticeId)
                .update();
        for (RankRule rule : rules) {
            jdbcClient.sql("""
                    INSERT INTO notice_rank_rule
                        (notice_id, complex_name, segment, area_from, area_below, rank_no, kind, regions, min_count,
                         rule_text, quote, quote_page, model, created_at)
                    VALUES (:noticeId, :complexName, :segment, :areaFrom, :areaBelow, :rankNo, :kind, :regions, :minCount,
                            :text, :quote, :quotePage, :model, NOW())
                    """)
                    .param("noticeId", noticeId)
                    .param("complexName", rule.complexName())
                    .param("segment", rule.segment())
                    .param("areaFrom", rule.areaFrom())
                    .param("areaBelow", rule.areaBelow())
                    .param("rankNo", rule.rankNo())
                    .param("kind", rule.kind())
                    .param("regions", rule.regions())
                    .param("minCount", rule.minCount())
                    .param("text", rule.text())
                    .param("quote", rule.quote())
                    .param("quotePage", rule.quotePage())
                    .param("model", model)
                    .update();
        }
    }

    // 공고 하나의 순위 기준을 공고문에 적힌 순서로(저장한 순서)
    public List<RankRule> findByNoticeId(long noticeId) {
        return jdbcClient.sql("""
                SELECT complex_name AS complexName, segment, area_from AS areaFrom, area_below AS areaBelow,
                       rank_no AS rankNo, kind, regions, min_count AS minCount, rule_text AS text,
                       quote, quote_page AS quotePage
                FROM notice_rank_rule
                WHERE notice_id = :noticeId
                ORDER BY rank_rule_id
                """)
                .param("noticeId", noticeId)
                .query(RankRule.class).list();
    }
}
