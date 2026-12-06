package com.example.zipfit.repository;

import com.example.zipfit.constant.NoticeExtractStatus;
import com.example.zipfit.domain.Notice;
import com.example.zipfit.dto.notice.RegionCountResponseDto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.List;

/**
 공고(notice 표) DB 접근
 JpaRepository<Notice, Long>: Notice 엔티티, PK(id) 타입은 Long
 save(), findById(), findAll() 등 기본 기능은 자동으로 제공됨.
 */
@Repository
public interface NoticeRepository extends JpaRepository<Notice, Long> {
    // 지정한 추출 상태의 공고를 공고 ID 내림차순으로 조회한다. 전체 건수 집계 없이 다음 페이지 여부를 확인한다.
    Slice<Notice> findByExtractStatusOrderByIdDesc(NoticeExtractStatus extractStatus, Pageable pageable);

    Optional<Notice> findByIdAndExtractStatus(Long id, NoticeExtractStatus extractStatus);

    // LH 공고 식별번호로 찾기. 이미 수집한 공고인지 확인할 때 씀.
    Optional<Notice> findByPanId(String panId);

    boolean existsBySourceAndDetailUrl(String source, String detailUrl);

    // 제목이 [정정공고] 로 시작하는 공고 모두 찾기
    List<Notice> findByTitleStartingWith(String prefix);

    //제목이 똑같은 공고 중 가장 최근에 게시된 1건 찾기. 원공고 찾기용
    Optional<Notice> findFirstByTitleOrderByPostDateDesc(String title);

    // 이 공고를 정정한 공고 중 가장 최근 1건. 상세에서 정정공고로 안내할 때 씀
    Optional<Notice> findFirstByOriginalNoticeIdOrderByPostDateDesc(Long originalNoticeId);

    // 공고 마감일이 day보다 앞인데 아직 접수마감이 아닌 LH 공고
    @Query("""
            SELECT n FROM Notice n
            WHERE n.source = 'LH' AND n.status <> '접수마감' AND n.closeDate < :day
            """)
    List<Notice> findLhOpenClosedBefore(@Param("day") java.time.LocalDateTime day);

    // 승인된 SH 공고는 검수한 청약 일정으로 접수 상태를 갱신한다.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Notice n
            SET n.status = CASE
                WHEN n.applyEndDate < :now THEN '접수마감'
                WHEN n.applyStartDate <= :now THEN '접수중'
                ELSE '공고중'
            END
            WHERE n.source = 'SH'
              AND n.extractStatus = com.example.zipfit.constant.NoticeExtractStatus.APPROVED
              AND n.applyEndDate IS NOT NULL
            """)
    int refreshShApplicationStatuses(@Param("now") java.time.LocalDateTime now);

    // 접수마감이 아닌 대상 유형 LH 공고 중 상세 API에서 받을 것이 남은 공고 번호 (새 공고부터)
    // (가) 첨부파일 목록을 아직 못 받음 (나) 접수 기간이 비어 있음 (다) 공급정보 소재지를 아직 안 찾아봄(NULL)
    // 소재지는 한 번 찾아보면 못 찾아도 빈 글자로 남겨서 (다)에 다시 잡히지 않음
    @Query("""
            SELECT n.id FROM Notice n
            WHERE n.source = 'LH' AND n.status <> '접수마감' AND n.aisTpCd IN :aisTypes
              AND (NOT EXISTS (SELECT 1 FROM NoticeFile f WHERE f.notice = n)
                   OR (n.applyStartDate IS NULL AND n.applyEndDate IS NULL)
                   OR EXISTS (SELECT 1 FROM SupplyUnit s WHERE s.notice = n AND s.location IS NULL))
            ORDER BY n.id DESC
            """)
    List<Long> findOpenTargetIdsNeedingDetail(@Param("aisTypes") List<String> aisTypes, Pageable pageable);

    // 접수마감이 아닌 대상 유형 LH 공고 중 공급정보를 아직 못 받은 공고 번호 (새 공고부터)
    @Query("""
            SELECT n.id FROM Notice n
            WHERE n.source = 'LH' AND n.status <> '접수마감' AND n.aisTpCd IN :aisTypes
              AND NOT EXISTS (SELECT 1 FROM SupplyUnit s WHERE s.notice = n)
            ORDER BY n.id DESC
            """)
    List<Long> findOpenTargetIdsWithoutSupplies(@Param("aisTypes") List<String> aisTypes, Pageable pageable);

    // 목록 조회. 서비스가 다루는 유형만 보여 준다: 국민임대(07)·행복주택(10)·전세임대(17)·매입임대(26)·행복주택 신혼희망(42)·통합공공임대(48·51)
    // 이 코드는 조건을 추출하는 유형(NoticeExtractRunner.TARGET_AIS_TYPES)과 같아야 한다. 유형을 늘리면 아래 두 쿼리도 같이 고친다
    // 영구임대·공공임대·집주인임대·공공분양·가정어린이집 등은 조건도 접수 기간도 받지 않아 목록에서 뺀다(상세 주소로는 열림)
    // 토지(01)·상가(22) 제외, 정정된 원공고 숨김, 유형·지역은 값이 있을 때만 필터
    // SH 공고는 LH 유형 코드가 비어 있어서(NULL) IS NULL을 같이 봐야 목록에 나옴 (NULL은 IN 비교에서 빠짐)
    // 정렬은 최신 게시일 순. SH 공고는 게시일이 없어 등록 시각으로 대신하고, 같은 날짜면 공고 번호로 한 번 더 정렬
    @Query("""
            SELECT n FROM Notice n
            WHERE (n.uppAisTpCd IS NULL OR n.uppAisTpCd NOT IN ('01', '22'))
              AND (n.aisTpCd IS NULL OR n.aisTpCd IN ('07', '10', '17', '26', '42', '48', '51'))
              AND (n.source IS NULL OR n.source <> 'SH'
                   OR n.extractStatus = com.example.zipfit.constant.NoticeExtractStatus.APPROVED)
              AND n.id NOT IN (
                  SELECT c.originalNoticeId FROM Notice c
                  WHERE c.originalNoticeId IS NOT NULL)
              AND (:supplyType IS NULL OR n.supplyType = :supplyType)
              AND (:region IS NULL OR n.region = :region)
              AND (:includeClosed = TRUE
                   OR ((n.status IS NULL OR n.status <> '접수마감')
                       AND (n.applyEndDate IS NULL OR n.applyEndDate >= :today)))
            ORDER BY COALESCE(n.postDate, n.firstSeenAt) DESC, n.id DESC
            """)
    Page<Notice> findNoticeList(@Param("supplyType") String supplyType,
                                @Param("region") String region,
                                @Param("includeClosed") boolean includeClosed,
                                @Param("today") LocalDateTime today,
                                Pageable pageable);

    // 지역별 공고 수 (#10). 세는 대상은 위 목록 조회와 같아야 해서 WHERE 조건을 똑같이 맞춤
    // 접수 중 수(openCount)도 목록이 기본으로 보여 주는 공고와 같게 센다: 접수마감이 아니고, 접수 마감일이 today(오늘 0시)보다 앞이 아닌 공고
    // SELECT new ...(): 묶은 결과 한 줄을 엔티티가 아니라 응답 record로 바로 만든다
    // 지역이 비어 있는 공고(SH 등록 공고)는 어느 지역에도 넣을 수 없어 뺀다
    @Query("""
            SELECT new com.example.zipfit.dto.notice.RegionCountResponseDto(
                n.region,
                SUM(CASE WHEN (n.status IS NULL OR n.status <> '접수마감')
                              AND (n.applyEndDate IS NULL OR n.applyEndDate >= :today)
                         THEN 1L ELSE 0L END),
                COUNT(n))
            FROM Notice n
            WHERE (n.uppAisTpCd IS NULL OR n.uppAisTpCd NOT IN ('01', '22'))
              AND (n.aisTpCd IS NULL OR n.aisTpCd IN ('07', '10', '17', '26', '42', '48', '51'))
              AND (n.source IS NULL OR n.source <> 'SH'
                   OR n.extractStatus = com.example.zipfit.constant.NoticeExtractStatus.APPROVED)
              AND n.id NOT IN (
                  SELECT c.originalNoticeId FROM Notice c
                  WHERE c.originalNoticeId IS NOT NULL)
              AND n.region IS NOT NULL
              AND (:supplyType IS NULL OR n.supplyType = :supplyType)
            GROUP BY n.region
            ORDER BY COUNT(n) DESC, n.region ASC
            """)
    List<RegionCountResponseDto> countByRegion(@Param("supplyType") String supplyType,
                                               @Param("today") java.time.LocalDateTime today);

    // 인터넷 접수 마감 일시 칸만 바꾼다. 공고를 통째로 다시 저장하면 그사이 다른 작업이 바꾼 상태·추출 상태를 되돌릴 수 있다.
    // 읽는 사이 접수 마감일이 바뀐 공고는 건드리지 않는다 (다음에 돌 때 새 날짜로 다시 읽음)
    @Modifying
    @Transactional
    @Query("UPDATE Notice n SET n.applyDeadline = :deadline WHERE n.id = :id AND n.applyEndDate = :endDate")
    int updateApplyDeadline(@Param("id") Long id,
                            @Param("endDate") java.time.LocalDateTime endDate,
                            @Param("deadline") java.time.LocalDateTime deadline);
}
