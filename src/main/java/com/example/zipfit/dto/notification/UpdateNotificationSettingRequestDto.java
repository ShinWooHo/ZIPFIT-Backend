package com.example.zipfit.dto.notification;

import java.time.LocalDateTime;

public record UpdateNotificationSettingRequestDto(
        Boolean newNoticeYn,
        Boolean recommendYn,
        String channel,
        String contact,
        LocalDateTime consentAt
) {}
