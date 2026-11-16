package com.example.zipfit.controller;

import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.notification.UpdateNotificationSettingRequestDto;
import com.example.zipfit.jwt.JwtPrincipal;
import com.example.zipfit.service.UserService;
import com.example.zipfit.util.ResponseUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원 전용 API (로그인 필요)
 * 알림 설정 조회, 수정 등 로그인한 회원만 사용할 수 있는 기능
 */
@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    /**
     * 알림 설정 조회 (GET /user/notification-setting, API 31)
     * 로그인한 회원의 알림 설정을 반환
     * 성공: 200 + { data: { newNoticeYn, recommendYn, channel, contact, consentAt } }
     */
    @GetMapping("/notification-setting")
    public ResponseEntity<ApiResponse<UpdateNotificationSettingRequestDto>> getNotificationSetting(
            @AuthenticationPrincipal JwtPrincipal principal) {
        return ResponseUtil.success(
                SuccessCode.NOTIFICATION_SETTING_FETCHED,
                userService.getNotificationSetting(principal.userId())
        );
    }

    /**
     * 알림 설정 수정 (PUT /user/notification-setting, API 32)
     * 로그인한 회원의 알림 설정을 수정
     * 요청: { newNoticeYn: true/false, recommendYn: true/false }
     * 성공: 200 + { data: { newNoticeYn, recommendYn, channel, contact, consentAt } }
     */
    @PutMapping("/notification-setting")
    public ResponseEntity<ApiResponse<UpdateNotificationSettingRequestDto>> updateNotificationSetting(
            @AuthenticationPrincipal JwtPrincipal principal,
            @RequestBody UpdateNotificationSettingRequestDto request) {
        return ResponseUtil.success(
                SuccessCode.NOTIFICATION_SETTING_UPDATED,
                userService.updateNotificationSetting(principal.userId(), request)
        );
    }
}
