package com.example.zipfit.repository;

import com.example.zipfit.domain.Notice;
import com.example.zipfit.domain.SupplyUnit;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

// 공급정보 표(supply_unit) 저장, 조회

public interface SupplyUnitRepository extends JpaRepository<SupplyUnit, Long>{
    boolean existsByNotice(Notice notice);// (중복방지) 공고의 정보가 이미 있는지
    // 공고 하나에 딸린 공급정보 전부 (저장된 순서대로)
    List<SupplyUnit> findByNoticeIdOrderByIdAsc(Long noticeId);
}