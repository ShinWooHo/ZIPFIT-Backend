package com.example.zipfit.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class NotificationSettingTest { // 32번 알림 설정: 켜고 끌 때 동의 시각(consentAt) 기록 확인

    @Test
    void 가입_때_동의하면_동의_시각이_있고_안_하면_없다() {
        assertNotNull(NotificationSetting.createForSignup(1L, "a@example.com", true).getConsentAt());
        assertNull(NotificationSetting.createForSignup(2L, "b@example.com", false).getConsentAt());
    }

    @Test
    void 가입_때_동의_안_했다가_새_공고_알림을_켜면_동의_시각을_기록한다() {
        NotificationSetting setting = NotificationSetting.createForSignup(1L, "a@example.com", false);
        LocalDateTime before = LocalDateTime.now();

        setting.updateSettings(true, null);

        assertTrue(setting.getNewNoticeYn());
        assertNotNull(setting.getConsentAt());
        assertTrue(!setting.getConsentAt().isBefore(before));
    }

    @Test
    void 알림을_모두_끄면_동의_시각을_지운다() {
        NotificationSetting setting = NotificationSetting.createForSignup(1L, "a@example.com", true);

        setting.updateSettings(false, false);

        assertNull(setting.getConsentAt());
    }

    @Test
    void 이미_켜져_있을_때_다른_알림을_켜도_동의_시각은_그대로다() {
        NotificationSetting setting = NotificationSetting.createForSignup(1L, "a@example.com", true);
        LocalDateTime first = setting.getConsentAt();

        setting.updateSettings(null, true);

        assertEquals(first, setting.getConsentAt());
    }

    @Test
    void 추천_알림만_켜도_동의_시각을_기록한다() {
        NotificationSetting setting = NotificationSetting.createForSignup(1L, "a@example.com", false);

        setting.updateSettings(null, true);

        assertNotNull(setting.getConsentAt());
    }

    @Test
    void 빈_값만_보내면_아무것도_바뀌지_않는다() {
        NotificationSetting off = NotificationSetting.createForSignup(1L, "a@example.com", false);
        off.updateSettings(null, null);
        assertNull(off.getConsentAt());

        NotificationSetting on = NotificationSetting.createForSignup(2L, "b@example.com", true);
        LocalDateTime first = on.getConsentAt();
        on.updateSettings(null, null);
        assertEquals(first, on.getConsentAt());
    }
}