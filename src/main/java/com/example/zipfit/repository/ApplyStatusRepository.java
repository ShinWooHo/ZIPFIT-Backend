package com.example.zipfit.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@Repository
@RequiredArgsConstructor
public class ApplyStatusRepository { // LH 공지사항 신청현황 글(apply_status_post)과 공고별 신청 숫자(notice_apply_status)
    private final JdbcClient jdbcClient;

    // 처리한 글 하나. result: SAVED(숫자 저장), NO_MATCH(우리 공고를 못 찾음), NO_DATA(숫자 없는 파일),
    // NO_FILE(첨부 없음), UNSUPPORTED(pdf가 아닌 첨부), REVIEW(자동 확인 실패)
    public record PostRecord(String bbsSn, String sysCd, String title, String housingType, LocalDate postedDate,
                             String fileName, LocalDate announceDate, String stage, String basis,
                             String result, String model) {
    }

    // 공고에 붙일 숫자 한 줄
    public record StatusRow(long noticeId, String complexName, String houseType, String groupName,
                            Integer recruitCount, int applicantCount) {
    }

    // 공고 하나를 조회할 때 글과 줄을 함께 읽은 한 줄
    public record NoticeStatusRow(long postId, String bbsSn, String sysCd, String title, LocalDate postedDate,
                                  LocalDate announceDate, String stage, String basis, String complexName,
                                  String houseType, String groupName, Integer recruitCount, Integer applicantCount) {
    }

    // 공고의 단지 하나(공고일·제목 포함). 신청현황 글을 공고에 이을 때 후보로 쓴다
    public record ComplexOfNotice(long noticeId, LocalDate noticeDate, String complexName, String title) {
    }

    // 이미 처리한 글 번호. 같은 글을 다시 받지 않으려고
    public Set<String> findProcessedBbsSns() {
        return Set.copyOf(jdbcClient.sql("SELECT bbs_sn FROM apply_status_post").query(String.class).list());
    }

    // 정정공고가 따로 올라온 원공고를 뺀 LH 공고의 단지 목록
    public List<ComplexOfNotice> findComplexes() {
        return jdbcClient.sql("""
                SELECT DISTINCT n.notice_id AS noticeId, DATE(n.notice_date) AS noticeDate,
                       s.sbd_lgo_nm AS complexName, n.title AS title
                FROM notice n
                JOIN supply_unit s ON s.notice_id = n.notice_id
                WHERE n.source = 'LH' AND s.sbd_lgo_nm IS NOT NULL AND s.sbd_lgo_nm <> ''
                  AND n.notice_id NOT IN (SELECT c.original_notice_id FROM notice c
                                          WHERE c.original_notice_id IS NOT NULL)
                """)
                .query(ComplexOfNotice.class).list();
    }

    // 글 하나와 거기서 읽은 줄을 함께 저장
    @Transactional
    public void save(PostRecord post, List<StatusRow> rows) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbcClient.sql("""
                INSERT INTO apply_status_post
                    (bbs_sn, sys_cd, title, housing_type, posted_date, file_name, announce_date, stage, basis,
                     result, model, created_at)
                VALUES (:bbsSn, :sysCd, :title, :housingType, :postedDate, :fileName, :announceDate, :stage, :basis,
                        :result, :model, NOW())
                """)
                .param("bbsSn", post.bbsSn())
                .param("sysCd", post.sysCd())
                .param("title", post.title())
                .param("housingType", post.housingType())
                .param("postedDate", post.postedDate())
                .param("fileName", post.fileName())
                .param("announceDate", post.announceDate())
                .param("stage", post.stage())
                .param("basis", post.basis())
                .param("result", post.result())
                .param("model", post.model())
                .update(key, "post_id");
        long postId = key.getKey().longValue();
        for (StatusRow row : rows) {
            jdbcClient.sql("""
                    INSERT INTO notice_apply_status
                        (post_id, notice_id, complex_name, house_type, group_name, recruit_count, applicant_count)
                    VALUES (:postId, :noticeId, :complexName, :houseType, :groupName, :recruitCount, :applicantCount)
                    """)
                    .param("postId", postId)
                    .param("noticeId", row.noticeId())
                    .param("complexName", row.complexName())
                    .param("houseType", row.houseType())
                    .param("groupName", row.groupName())
                    .param("recruitCount", row.recruitCount())
                    .param("applicantCount", row.applicantCount())
                    .update();
        }
    }

    // 공고 하나의 신청현황. 최근 글부터, 글 안에서는 파일에 적힌 순서.
    // 숫자는 정정공고 중 가장 나중 것에 붙어 있으므로, 원공고·앞선 정정공고를 열어도 보이게 같은 묶음 전체에서 찾는다
    // (up: 이 공고에서 원공고 쪽으로 거슬러 올라감, family: 거기서 정정공고 쪽으로 다시 내려옴)
    public List<NoticeStatusRow> findByNoticeId(long noticeId) {
        return jdbcClient.sql("""
                WITH RECURSIVE up AS (
                    SELECT notice_id, original_notice_id FROM notice WHERE notice_id = :noticeId
                    UNION
                    SELECT n.notice_id, n.original_notice_id FROM notice n JOIN up ON n.notice_id = up.original_notice_id
                ), family AS (
                    SELECT notice_id FROM up
                    UNION
                    SELECT n.notice_id FROM notice n JOIN family ON n.original_notice_id = family.notice_id
                )
                SELECT p.post_id AS postId, p.bbs_sn AS bbsSn, p.sys_cd AS sysCd, p.title AS title,
                       p.posted_date AS postedDate, p.announce_date AS announceDate, p.stage AS stage, p.basis AS basis,
                       s.complex_name AS complexName, s.house_type AS houseType, s.group_name AS groupName,
                       s.recruit_count AS recruitCount, s.applicant_count AS applicantCount
                FROM notice_apply_status s
                JOIN apply_status_post p ON p.post_id = s.post_id
                WHERE s.notice_id IN (SELECT notice_id FROM family)
                ORDER BY p.posted_date DESC, p.post_id DESC, s.status_id
                """)
                .param("noticeId", noticeId)
                .query(NoticeStatusRow.class).list();
    }
}
