package com.example.zipfit.dto.notification;

/**
 * 관심 조건 조회 응답 DTO
 * GET /users/me/notification-interests 응답에 사용
 */
public record NotificationInterestResponseDto(
        Long interestId,
        String region,
        String supplyType
) {}
