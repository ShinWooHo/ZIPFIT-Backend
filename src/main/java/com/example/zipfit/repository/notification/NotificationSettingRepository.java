package com.example.zipfit.repository.notification;

import com.example.zipfit.entity.NotificationSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * 알림 설정(notification_setting 표) DB 접근
 * JpaRepository<NotificationSetting, Long>: NotificationSetting 엔티티, PK(회원번호) 타입은 Long
 */
@Repository
public interface NotificationSettingRepository extends JpaRepository<NotificationSetting, Long> {
}
