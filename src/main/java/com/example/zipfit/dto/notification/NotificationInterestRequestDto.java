package com.example.zipfit.dto.notification;

/**
 * 관심 조건 등록 요청 DTO
 * POST /users/me/notification-interests 요청 본문에 사용
 */
public record NotificationInterestRequestDto(
        String region,
        String supplyType
) {}
