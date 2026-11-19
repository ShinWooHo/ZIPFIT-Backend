package com.example.zipfit.controller;

import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.notification.UpdateNotificationSettingRequestDto;
import com.example.zipfit.dto.user.ProfileDataDto;
import com.example.zipfit.jwt.JwtPrincipal;
import com.example.zipfit.jwt.RefreshTokenCookieFactory;
import com.example.zipfit.service.UserProfileService;
import com.example.zipfit.service.UserService;
import com.example.zipfit.util.ResponseUtil;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 회원 전용 API (로그인 필요)
 * 알림 설정 조회, 수정 등 로그인한 회원만 사용할 수 있는 기능
 */
@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final UserProfileService userProfileService;
    private final RefreshTokenCookieFactory refreshTokenCookieFactory;

    /**
     * 내 추가 정보 조회 (GET /users/me/profile)
     * 성공: 200 + data(추가 정보 8개) 아직 저장 안했으면 data 없이 200
     */
    @GetMapping("/me/profile")
    public ResponseEntity<ApiResponse<ProfileDataDto>> getProfile(@AuthenticationPrincipal JwtPrincipal loginUser) {
        return ResponseUtil.success(SuccessCode.PROFILE_FETCHED,
                userProfileService.getProfile(loginUser.userId()));
    }

    /**
     * 내 추가 정보 저장 (PUT /users/me/profile)
     * 8개를 한번에 받아서 통째로 덮어씀
     * 입력값이 틀리면 400 에러
     */
    @PutMapping("/me/profile")
    public ResponseEntity<ApiResponse<Void>> saveProfile(@AuthenticationPrincipal JwtPrincipal loginUser, @Valid @RequestBody ProfileDataDto request) {
        userProfileService.saveProfile(loginUser.userId(), request);
        return ResponseUtil.success(SuccessCode.PROFILE_SAVED);
    }

    /**
     * 회원 탈퇴 (DELETE /users/me, API 35)
     * 회원 정보를 바로 지우고, 브라우저의 리프레시 토큰 쿠키도 지움 (로그아웃과 같은 방식)
     * 성공: 200 + WITHDRAW_SUCCESS
     */
    @DeleteMapping("/me")
    public ResponseEntity<ApiResponse<Void>> withdraw(@AuthenticationPrincipal JwtPrincipal loginUser) {
        userService.withdraw(loginUser.userId());
        SuccessCode successCode = SuccessCode.WITHDRAW_SUCCESS;
        return ResponseEntity.status(successCode.getStatus()).header(HttpHeaders.SET_COOKIE,
                refreshTokenCookieFactory.delete().toString())
                .body(ApiResponse.success(successCode, null));
    }

    /**
     * 알림 설정 조회 (GET /user/notification-setting, API 31)
     * 로그인한 회원의 알림 설정을 반환
     * 성공: 200 + { data: { newNoticeYn, recommendYn, channel, contact, consentAt } }
     */
    @GetMapping("/me/notification-setting")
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
    @PutMapping("/me/notification-setting")
    public ResponseEntity<ApiResponse<UpdateNotificationSettingRequestDto>> updateNotificationSetting(
            @AuthenticationPrincipal JwtPrincipal principal,
            @RequestBody UpdateNotificationSettingRequestDto request) {
        return ResponseUtil.success(
                SuccessCode.NOTIFICATION_SETTING_UPDATED,
                userService.updateNotificationSetting(principal.userId(), request)
        );
    }
}
