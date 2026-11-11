package com.example.zipfit.controller.user;

import com.example.zipfit.common.response.ApiResponse;
import com.example.zipfit.common.response.SuccessCode;
import com.example.zipfit.dto.auth.request.LoginRequest;
import com.example.zipfit.dto.auth.response.LoginResponse;
import com.example.zipfit.dto.user.request.SignupRequest;
import com.example.zipfit.security.RefreshTokenCookieFactory;
import com.example.zipfit.service.auth.AuthService;
import com.example.zipfit.service.user.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * 인증 API(로그인 없이 쓴느 것: 회원가입, 로그인 등)
 * 주소는 모두 /auth로 시작함.
 */
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {
    private final UserService userService;
    private final AuthService authService;
    private final RefreshTokenCookieFactory refreshTokenCookieFactory;

    /**
     * 회원가입 (POST /auth/signup, API 27)
     * 성공: 201 + { success: true, code: "SIGNUP_SUCCESS", message, data: 회원번호 }
     */
    @PostMapping("/signup")
    public ResponseEntity<ApiResponse<Long>> signup(@Valid @RequestBody SignupRequest request) {
        Long userId = userService.signup(request);
        SuccessCode successCode = SuccessCode.SIGNUP_SUCCESS;
        return ResponseEntity.status(successCode.getStatus()).body(ApiResponse.success(successCode, userId));
    }

    /**
     * 이메일 중복 확인 (GET /auth/check-email?email=..., API 28)
     * 사용 가능: 200 + EMAIL_AVAILABLE / 이미 가입됨: 409 + DUPLICATE_EMAIL
     */
    @GetMapping("/check-email")
    public ResponseEntity<ApiResponse<Void>> checkEmail(
            @RequestParam
            @NotBlank(message = "이메일을 입력해 주세요.")
            @Email(message = "이메일 형식이 올바르지 않습니다.")
            String email) {
        userService.checkEmail(email);
        SuccessCode successCode = SuccessCode.EMAIL_AVAILABLE;
        return ResponseEntity.status(successCode.getStatus()).body(ApiResponse.success(successCode, null));
    }

    /**
     * 로그인 (POST /auth/login, API 29)
     * 성공: 200 + 본문 { data: { accessToken, expiredsIn } } + Set-Cookie: refresh_token(HttpOnly)
     * 실패: 401 + LOGIN_FAILED
     */
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<LoginResponse>> login(@Valid @RequestBody LoginRequest request) {
        AuthService.LoginResult result = authService.login(request);
        SuccessCode successCode = SuccessCode.LOGIN_SUCCESS;
        return ResponseEntity.status(successCode.getStatus())
                .header(HttpHeaders.SET_COOKIE,
                        refreshTokenCookieFactory.create(result.refreshToken()).toString())
                .body(ApiResponse.success(successCode,
                        new LoginResponse(result.accessToken(), result.expiresIn())));
    }

    /**
     * 토큰 재발급 (POST /auth/refresh, API 30)
     * 요청: 본문 없음. 브라우저가 refresh_token 쿠키를 자동으로 붙여 보냄
     * 성공: 200 + 새 accessToken (본문) + 새 refresh_token 쿠키 (이전 쿠키는 덮어씀)
     * 실패: 401 + INVALID_REFRESH_TOKEN -> 프론트는 로그인 화면으로 보냄
     */
    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<LoginResponse>> refresh(@CookieValue(name = RefreshTokenCookieFactory.COOKIE_NAME, required = false) String refreshToken) {
        AuthService.LoginResult result = authService.refresh(refreshToken);
        SuccessCode successCode = SuccessCode.TOKEN_REFRESHED;
        return ResponseEntity.status(successCode.getStatus())
                .header(HttpHeaders.SET_COOKIE,
                        refreshTokenCookieFactory.create(result.refreshToken()).toString())
                .body(ApiResponse.success(successCode,
                        new LoginResponse(result.accessToken(), result.expiresIn())));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(@CookieValue(name = RefreshTokenCookieFactory.COOKIE_NAME, required = false) String refreshToken) {
        authService.logout(refreshToken);
        SuccessCode successCode = SuccessCode.LOGOUT_SUCCESS;
        return ResponseEntity.status(successCode.getStatus())
                .header(HttpHeaders.SET_COOKIE,
                        refreshTokenCookieFactory.delete().toString())
                .body(ApiResponse.success(successCode, null));
    }
}
