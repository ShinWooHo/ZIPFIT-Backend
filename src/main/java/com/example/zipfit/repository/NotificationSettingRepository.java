package com.example.zipfit.repository;

import com.example.zipfit.domain.NotificationSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query; // 필요한 회원 번호와 이메일만 DB에서 읽어요.
import org.springframework.stereotype.Repository;
import java.util.List; // 조건에 맞는 여러 회원을 목록으로 받아요.

/**
 * 알림 설정(notification_setting 표) DB 접근
 * JpaRepository<NotificationSetting, Long>: NotificationSetting 엔티티, PK(회원번호) 타입은 Long
 */
@Repository
public interface NotificationSettingRepository extends JpaRepository<NotificationSetting, Long> {
    @Query("""
            select u.id as userId, u.email as email
            from User u, NotificationSetting s
            where u.id = s.userId and s.recommendYn = true and s.channel = 'EMAIL'
            """) // 추천 알림을 켠 설정과 같은 회원 번호의 가입 이메일을 찾아요.
    List<RecommendationSubscriber> findRecommendationSubscribers(); // 호출할 때마다 DB의 현재 수신 목록을 가져와요.

    interface RecommendationSubscriber { // 발송에 필요한 두 값만 담아요.
        Long getUserId(); // 이 회원의 기본 답변과 발송 이력을 찾을 때 써요.
        String getEmail(); // 추천 이메일을 받을 가입 주소예요.
    } // 수신 목록 한 줄의 모양이에요.
}
