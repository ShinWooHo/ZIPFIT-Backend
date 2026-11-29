package com.example.zipfit.repository;

import com.example.zipfit.domain.NotificationInterest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

/**
 * 알림 관심 조건(notification_interest 표) DB 접근
 * 회원별 관심 지역과 관심 공급 유형을 하나의 테이블에서 조회하고 저장
 */
@Repository
public interface NotificationInterestRepository extends JpaRepository<NotificationInterest, Long> {

    /** 회원의 모든 관심 조건 조회 */
    List<NotificationInterest> findByUserId(Long userId);

    /** 회원의 모든 관심 조건 삭제 */
    void deleteByUserId(Long userId);
}
