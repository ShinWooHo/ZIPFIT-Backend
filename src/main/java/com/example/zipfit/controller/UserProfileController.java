package com.example.zipfit.controller;

import com.example.zipfit.constant.SuccessCode;
import com.example.zipfit.dto.ApiResponse;
import com.example.zipfit.dto.user.ProfileDataDto;
import com.example.zipfit.jwt.JwtPrincipal;
import com.example.zipfit.service.UserProfileService;
import com.example.zipfit.util.ResponseUtil;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/users/me")
public class UserProfileController {

    private final UserProfileService userProfileService;

    /**
     * 내 추가 정보 조회 (GET /users/me/profile)
     * 성공: 200 + data(추가 정보 8개) 아직 저장 안했으면 data 없이 200
     */
    @GetMapping("/profile")
    public ResponseEntity<ApiResponse<ProfileDataDto>> getProfile(@AuthenticationPrincipal JwtPrincipal loginUser) {
        return ResponseUtil.success(SuccessCode.PROFILE_FETCHED,
                userProfileService.getProfile(loginUser.userId()));
    }

    /**
     * 내 추가 정보 저장 (PUT /users/me/profile)
     * 8개를 한번에 받아서 통째로 덮어씀
     * 입력값이 틀리면 400 에러
     */
    @PutMapping("/profile")
    public ResponseEntity<ApiResponse<Void>> saveProfile(@AuthenticationPrincipal JwtPrincipal loginUser, @Valid @RequestBody ProfileDataDto request) {
        userProfileService.saveProfile(loginUser.userId(), request);
        return ResponseUtil.success(SuccessCode.PROFILE_SAVED);
    }
}
