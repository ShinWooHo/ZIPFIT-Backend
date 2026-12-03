package com.example.zipfit.domain;

import com.example.zipfit.constant.NoticeExtractStatus;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 공고 (notice)
 LH 공고 목록 API에서 받아온 공고 한 건.
 pan_id(LH 공고 식별번호)가 UNIQUE라서 같은 공고가 두 번 저장되지 않음.
 */
@Entity
@Table(name = "notice")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA용 빈 생성자.
public class Notice {

    // 공고 번호. DB의 AUTO_INCREMENT가 저장할 때 자동으로 붙음.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "notice_id")
    private Long id;

    // 출처 기관 (LH, SH)
    @Column(name = "source", length = 10)
    private String source;

    // LH 공고 식별번호 (PAN_ID). 상세·공급정보 API를 부를 때 씀.
    @Column(name = "pan_id", length = 30, unique = true)
    private String panId;

    // 공고 유형 코드 (UPP_AIS_TP_CD, 예: 06 임대주택)
    @Column(name = "upp_ais_tp_cd", length = 5)
    private String uppAisTpCd;

    // 세부 유형 코드 (AIS_TP_CD, 예: 07 국민임대)
    @Column(name = "ais_tp_cd", length = 5)
    private String aisTpCd;

    // 공급정보 구분 코드 (SPL_INF_TP_CD). 상세 API 호출에 필요.
    @Column(name = "spl_inf_tp_cd", length = 5)
    private String splInfTpCd;

    // 연계시스템 구분 코드 (CCR_CNNT_SYS_DS_CD). 상세 API 호출에 필요.
    @Column(name = "ccr_cnnt_sys_ds_cd", length = 5)
    private String ccrCnntSysDsCd;

    // 공급 유형 이름 (예: "국민임대")
    @Column(name = "supply_type", length = 40)
    private String supplyType;

    // 공고명
    @Column(name = "title", length = 300)
    private String title;

    // 지역 (시)
    @Column(name = "region", length = 50)
    private String region;

    // 모집공고일
    @Column(name = "notice_date")
    private LocalDateTime noticeDate;

    // 게시일
    @Column(name = "post_date")
    private LocalDateTime postDate;

    // 공고 마감일
    @Column(name = "close_date")
    private LocalDateTime closeDate;

    // 접수 시작일 (상세 API에서 채움)
    @Column(name = "apply_start_date")
    private LocalDateTime applyStartDate;

    // 접수 마감일 (상세 API에서 채움)
    @Column(name = "apply_end_date")
    private LocalDateTime applyEndDate;

    // 인터넷 접수 마감 일시 (공고문에서 읽음). API는 날짜만 줘서 시각은 여기 따로 둔다.
    // null이면 시각을 모르는 것이라 접수 마감일 그날 끝까지로 본다. 저장은 NoticeRepository.updateApplyDeadline이 한다
    @Column(name = "apply_deadline")
    private LocalDateTime applyDeadline;

    // 신청 방식
    @Column(name = "apply_method", length = 50)
    private String applyMethod;

    // 공고 상태
    @Column(name = "status", length = 20)
    private String status;

    // 정정공고 여부
    @Column(name = "is_correction")
    private Boolean isCorrection;

    // 원 공고 번호 (정정공고일 때만)
    @Column(name = "original_notice_id")
    private Long originalNoticeId;

    // LH 공고 상세 페이지 주소
    @Column(name = "detail_url", length = 500)
    private String detailUrl;

    // 처음 수집한 시각. 저장 직전에 자동으로 채움.
    @Column(name = "first_seen_at")
    private LocalDateTime firstSeenAt;

    // 추출 상태의 enum 이름을 기존 VARCHAR 컬럼에 저장한다.
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "extract_status", length = 30)
    private NoticeExtractStatus extractStatus;

    // 마지막으로 바뀐 시각
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /**
     * 공고 만들기. Notice.builder()로 만듦.
     * 목록 API에서 받을 수 있는 값만 받고 접수일 등은 상세 수집 때 채움
     */
    @Builder
    private Notice(String source,
                   String panId,
                   String uppAisTpCd,
                   String aisTpCd,
                   String splInfTpCd,
                   String ccrCnntSysDsCd,
                   String supplyType,
                   String title,
                   String region,
                   LocalDateTime postDate,
                   LocalDateTime closeDate,
                   String status,
                   String detailUrl) {
        this.source = source;
        this.panId = panId;
        this.uppAisTpCd = uppAisTpCd;
        this.aisTpCd = aisTpCd;
        this.splInfTpCd = splInfTpCd;
        this.ccrCnntSysDsCd = ccrCnntSysDsCd;
        this.supplyType = supplyType;
        this.title = title;
        this.region = region;
        this.postDate = postDate;
        this.closeDate = closeDate;
        this.status = status;
        this.detailUrl = detailUrl;
        // LH · SH 모두 처음엔 추출 대기(PENDING). SH는 등록 직후 AI 추출이 돌고, 끝나면 항상 검수 필요가 된다.
        this.extractStatus = NoticeExtractStatus.PENDING;
    }

    /**
     이미 저장된 공고를 다시 수집했을 때, 바뀔 수 있는 값만 갱신.
     공고명이 정정되거나, 상태가 공고중 - 접수마감으로 바뀌는 경우
     */
    public void updateFromList(String title, LocalDateTime closeDate, String status) {
        this.title = title;
        this.closeDate = closeDate;
        this.status = status;
    }

    // 상세 API에서 받은 접수 시작·마감일 채우기
    public void updateFromDetail(LocalDateTime applyStartDate, LocalDateTime applyEndDate) {
        if (!java.util.Objects.equals(this.applyEndDate, applyEndDate)) {
            this.applyDeadline = null; // 마감 날짜가 바뀌면 전에 읽은 마감 시각은 버린다 (새 날짜로 다시 읽음)
        }
        this.applyStartDate = applyStartDate;
        this.applyEndDate = applyEndDate;
    }

    // 정정공고로 표시하고 원공고 번호를 연결. 원공고를 못 찾았으면 originalNoticeId는 null로 둔다.
    public void markCorrection(Long originalNoticeId) {
        this.isCorrection = true;
        this.originalNoticeId = originalNoticeId;
    }

    // DB에 처음 INSERT되기 직전에 JPA가 자동으로 불러옴.
    @PrePersist
    void onCreate() {
        this.firstSeenAt = LocalDateTime.now();
        this.updatedAt = this.firstSeenAt;
    }

    // DB 값이 바뀌기(UPDATE) 직전에 JPA가 자동으로 불러옴.
    @PreUpdate
    void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
