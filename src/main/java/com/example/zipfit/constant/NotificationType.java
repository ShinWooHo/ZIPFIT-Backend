package com.example.zipfit.constant;

/**
 * 알림 종류 (notification_log.noti_type에 이 이름 그대로 저장)
 * 같은 회원 · 같은 공고 · 같은 종류는 표의 UNIQUE 키 때문에 한번만 기록돼서 두 번 보내지 않음
 */
public enum NotificationType {
    NEW_NOTICE, // 41번 새 공고 알림
    RECOMMEND   // 22번 추천 알림
}
