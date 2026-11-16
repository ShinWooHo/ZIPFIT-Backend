package com.example.zipfit.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

/**
 * 알림 설정 (notification_setting 표)
 * 회원 한 명당 한 줄. PK가 회원 번호(user_id)라서 users와 1:1
 * 회원가입 때 같이 만들고, 알림 설정 화면에서 켜고 끔.
 */
@Entity
@Table(name = "notification_setting")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationSetting {

    /**
     * 회원 번호 (users.user_id와 같은 값)
     */
    @Id
    @Column(name = "user_id")
    private Long userId;

    /**
     * 새 공고 알림 여부
     */
    @Column(name = "new_notice_yn")
    private Boolean newNoticeYn;

    /**
     * 추천 공고 알림 여부 기본값 false
     */
    @Column(name = "recommend_yn")
    private Boolean recommendYn;


    /**
     * 수신 채널 지금은 "EMAIL" (카카오톡은 나중에 확장)
     */
    @Column(name = "channel", length = 10)
    private String channel;

    /**
     * 수신 주소 이메일 채널이면 가입 이메일
     */
    @Column(name = "contact", length = 100)
    private String contact;

    /**
     * 알림 동의 시각. 동의 안 했으면 null
     */
    @Column(name = "consent_at")
    private LocalDateTime consentAt;

    /**
     * 회원가입 때 만들기. 동의했으면 동의 시각 기록.
     */
    public static NotificationSetting createForSignup(Long userId, String email, boolean agreed) {
        NotificationSetting setting = new NotificationSetting();
        setting.userId = userId;
        setting.newNoticeYn = agreed;
        setting.recommendYn = false;
        setting.channel = "EMAIL";
        setting.contact = email;
        setting.consentAt = agreed ? LocalDateTime.now() : null;
        return setting;
    }
    public void updateSettings(Boolean newNoticeYn, Boolean recommendYn) {
        if (newNoticeYn != null) {
            this.newNoticeYn = newNoticeYn;
        }
        if (recommendYn != null) {
            this.recommendYn = recommendYn;
        }
    }
}