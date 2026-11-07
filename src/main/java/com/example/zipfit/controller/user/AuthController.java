package com.example.zipfit.controller.user;

import com.example.zipfit.common.response.ApiResponse;
import com.example.zipfit.common.response.SuccessCode;
import com.example.zipfit.dto.user.request.SignupRequest;
import com.example.zipfit.service.user.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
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
}
