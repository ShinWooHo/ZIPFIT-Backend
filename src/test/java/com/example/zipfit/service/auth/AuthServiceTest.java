package com.example.zipfit.service.auth;

import com.example.zipfit.common.exception.BusinessException;
import com.example.zipfit.common.exception.ErrorCode;
import com.example.zipfit.dto.auth.request.LoginRequest;
import com.example.zipfit.entity.User;
import com.example.zipfit.entity.enums.MaritalStatus;
import com.example.zipfit.entity.enums.Role;
import com.example.zipfit.repository.user.UserRepository;
import com.example.zipfit.security.JwtProperties;
import com.example.zipfit.security.JwtProvider;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AuthService 로그인 단위 테스트 (DB 없이 가짜 저장소로 확인)
 * 비밀번호 암호화와 JWT는 진짜 객체를 써서 실제와 똑같이 확인
 */
public class AuthServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final RefreshTokenService refreshTokenService = mock(RefreshTokenService.class);
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final JwtProperties properties = new JwtProperties(randomKey(), Duration.ofMinutes(30), Duration.ofDays(14));
    private final JwtProvider jwtProvider = new JwtProvider(properties);
    private final AuthService authService = new AuthService(userRepository, passwordEncoder, jwtProvider, refreshTokenService, properties);

    private static String randomKey() {
        byte[] b = new byte[32];
        new SecureRandom().nextBytes(b);
        return Base64.getEncoder().encodeToString(b);
    }

    /**
     * 테스트용 회원 (비밀번호 "password123"을 BCrypt로 저장, 회원번호 7)
     * @return
     */
    private User savedUser() {
        User user = User.builder()
                .email("kim@example.com")
                .passwordHash(passwordEncoder.encode("password123"))
                .maritalStatus(MaritalStatus.SINGLE)
                .build();
        ReflectionTestUtils.setField(user, "id", 7L); // DB가 붙여 주는 번호를 직접 넣음
        return user;
    }

    @Test
    void 이메일과_비밀번호가_맞으면_두_토큰을_발급한다() {
        when(userRepository.findByEmail("kim@example.com")).thenReturn(Optional.of(savedUser()));
        when(refreshTokenService.issue(7L)).thenReturn("refresh-raw");

        AuthService.LoginResult result = authService.login(new LoginRequest("kim@example.com", "password123"));

        JwtProvider.AccessTokenInfo info = jwtProvider.parseAccessToken(result.accessToken());
        assertThat(info.userId()).isEqualTo(7L);
        assertThat(info.role()).isEqualTo(Role.USER);
        assertThat(result.refreshToken()).isEqualTo("refresh-raw");
        assertThat(result.expiresIn()).isEqualTo(1800); // 30분
    }

    @Test
    void 없는_이메일이면_LOGIN_FAILED() {
        when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody@example.com", "password123")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.LOGIN_FAILED);
        verify(refreshTokenService, never()).issue(any());
    }

    @Test
    void 비밀번호가_틀리면_LOGIN_FAILED() {
        when(userRepository.findByEmail("kim@example.com")).thenReturn(Optional.of(savedUser()));
        assertThatThrownBy(() -> authService.login(new LoginRequest("kim@example.com", "wrong-password")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.LOGIN_FAILED);
        verify(refreshTokenService, never()).issue(any());
    }

    @Test
    void 쿠키가_있으면_로그아웃할_때_리프레시_토큰을_폐기한다() {
        authService.logout("refresh-raw");

        verify(refreshTokenService).revoke("refresh-raw");
    }

    @Test
    void 쿠키가_없으면_로그아웃해도_아무것도_지우지_않는다() {
        authService.logout(null); // 쿠키 자체가 없음
        authService.logout(" ");  // 빈 값

        verify(refreshTokenService, never()).revoke(any());
    }
}
