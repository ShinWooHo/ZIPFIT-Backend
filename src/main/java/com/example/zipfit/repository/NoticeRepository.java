package com.example.zipfit.repository;

import com.example.zipfit.domain.Notice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.List;

/**
 공고(notice 표) DB 접근
 JpaRepository<Notice, Long>: Notice 엔티티, PK(id) 타입은 Long
 save(), findById(), findAll() 등 기본 기능은 자동으로 제공됨.
 */
@Repository
public interface NoticeRepository extends JpaRepository<Notice, Long> {
    // LH 공고 식별번호로 찾기. 이미 수집한 공고인지 확인할 때 씀.
    Optional<Notice> findByPanId(String panId);

    // 제목이 [정정공고] 로 시작하는 공고 모두 찾기
    List<Notice> findByTitleStartingWith(String prefix);

    //제목이 똑같은 공고 중 가장 최근에 게시된 1건 찾기. 원공고 찾기용
    Optional<Notice> findFirstByTitleOrderByPostDateDesc(String title);

    // 이 공고를 정정한 공고 중 가장 최근 1건. 상세에서 정정공고로 안내할 때 씀
    Optional<Notice> findFirstByOriginalNoticeIdOrderByPostDateDesc(Long originalNoticeId);

    // 목록 조회. 토지(01)·상가(22) 제외, 정정된 원공고 숨김, 유형·지역은 값이 있을 때만 필터
    @Query("""
            SELECT n FROM Notice n
            WHERE n.uppAisTpCd NOT IN ('01', '22')
              AND n.id NOT IN (
                  SELECT c.originalNoticeId FROM Notice c
                  WHERE c.originalNoticeId IS NOT NULL)
              AND (:supplyType IS NULL OR n.supplyType = :supplyType)
              AND (:region IS NULL OR n.region = :region)
            """)
    Page<Notice> findNoticeList(@Param("supplyType") String supplyType,
                                @Param("region") String region,
                                Pageable pageable);
}
