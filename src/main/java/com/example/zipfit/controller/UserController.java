package com.example.zipfit.controller;

import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.notification.UpdateNotificationSettingRequestDto;
import com.example.zipfit.dto.notification.NotificationInterestRequestDto;
import com.example.zipfit.dto.notification.NotificationInterestResponseDto;
import com.example.zipfit.dto.user.ChangePasswordRequestDto;
import com.example.zipfit.dto.user.MyAccountResponseDto;
import com.example.zipfit.dto.user.ProfileDataDto;
import com.example.zipfit.dto.user.UpdateMyAccountRequestDto;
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
import java.util.List;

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
     * 내 계정 정보 조회 (GET /users/me)
     * my 화면 '계정' 구역용, 이메일 · 이름 · 혼인 여부 · 혼인일 (비밀번호 · 권한은 안 보냄)
     * 성공: 200 + MY_ACCOUNT_FETCHED / 회원이 없으면 404 USER_NOT_FOUND
     */
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<MyAccountResponseDto>> getMyAccount(@AuthenticationPrincipal JwtPrincipal loginUser) {
        return ResponseUtil.success(SuccessCode.MY_ACCOUNT_FETCHED, userService.getMyAccount(loginUser.userId()));
    }

    /**
     * 내 계정 정보 수정 (PUT /users/me)
     * 요청: { name, maritalStatus, marriageDate } (이메일은 못 바꿈)
     * 성공: 200 + MY_ACCOUNT_UPDATED + 바뀐 계정 정보 / 기혼인데 혼인일 없음: 400 MARRIAGE_DATE_REQUIRED
     */
    @PutMapping("/me")
    public ResponseEntity<ApiResponse<MyAccountResponseDto>> updateMyAccount(@AuthenticationPrincipal JwtPrincipal loginUser,
                                                                             @Valid @RequestBody UpdateMyAccountRequestDto request) {
        return ResponseUtil.success(SuccessCode.MY_ACCOUNT_UPDATED, userService.updateMyAccount(loginUser.userId(), request));
    }

    /**
     * 비밀번호 변경 (PUT /users/me/password)
     * 요청: { currentPassword, newPassword }
     * 성공: 200 + PASSWORD_CHANGED. 모든 기기의 로그인을 끊고, 이 브라우저의 리프레시 쿠키도 지움 (로그아웃과 같은 방식)
     * 현재 비밀번호가 틀리면 400 CURRENT_PASSWORD_MISMATCH
     */
    @PutMapping("/me/password")
    public ResponseEntity<ApiResponse<Void>> changePassword(@AuthenticationPrincipal JwtPrincipal loginUser,
                                                            @Valid @RequestBody ChangePasswordRequestDto request) {
        userService.changePassword(loginUser.userId(), request);
        SuccessCode successCode = SuccessCode.PASSWORD_CHANGED;
        return ResponseEntity.status(successCode.getStatus())
                .header(HttpHeaders.SET_COOKIE,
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

    @GetMapping("/me/notification-interests")
    public ResponseEntity<ApiResponse<List<NotificationInterestResponseDto>>> getInterests(
            @AuthenticationPrincipal JwtPrincipal principal) {
        return ResponseUtil.success(SuccessCode.INTERESTS_FETCHED, userService.getInterests(principal.userId()));
    }

    @PostMapping("/me/notification-interests")
    public ResponseEntity<ApiResponse<NotificationInterestResponseDto>> registerInterest(
            @AuthenticationPrincipal JwtPrincipal principal,
            @RequestBody NotificationInterestRequestDto request) {
        return ResponseUtil.success(
                SuccessCode.INTEREST_REGISTERED,
                userService.registerInterest(principal.userId(), request)
        );
    }

    @DeleteMapping("/me/notification-interests/{interestId}")
    public ResponseEntity<ApiResponse<Void>> deleteInterest(
            @AuthenticationPrincipal JwtPrincipal principal,
            @PathVariable Long interestId) {
        userService.deleteInterest(principal.userId(), interestId);
        return ResponseUtil.success(SuccessCode.INTEREST_DELETED);
    }
}
