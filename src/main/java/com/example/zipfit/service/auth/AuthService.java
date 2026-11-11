package com.example.zipfit.service.auth;

import com.example.zipfit.common.exception.BusinessException;
import com.example.zipfit.common.exception.ErrorCode;
import com.example.zipfit.dto.auth.request.LoginRequest;
import com.example.zipfit.entity.User;
import com.example.zipfit.repository.user.UserRepository;
import com.example.zipfit.security.JwtProperties;
import com.example.zipfit.security.JwtProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로그인·재발급·로그아웃 로직
 * 지금은 로그인만 있음. 재발급·로그아웃은 나중에 추가
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    private final RefreshTokenService refreshTokenService;
    private final JwtProperties jwtProperties;

    /**
     * 로그인 (POST /auth/logn, API 29)
     * 이메일이 없거나 비밀번호가 틀리면 둘 다 LOGIN_FAILED
     * (어느 쪽이 틀렸는지 알려주면 가입된 이메일을 알아낼 수 있어서 일부러 같게 함)
     * 성공하면 액세스 토큰(JWT)과 리프레시 토큰(무작위 문자열)을 같이 발급
     */
    @Transactional
    public LoginResult login(LoginRequest loginRequest) {
        User user = userRepository.findByEmail(loginRequest.email())
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));

        if (user.getPasswordHash() == null || !passwordEncoder.matches(loginRequest.password(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.LOGIN_FAILED);
        }

        String accessToken = jwtProvider.createAccessToken(user.getId(), user.getRole());
        String refreshToken = refreshTokenService.issue(user.getId());
        long expiresIn = jwtProperties.accessTokenValidity().toSeconds();
        return new LoginResult(accessToken, refreshToken, expiresIn);
    }

    /**
     * 토큰 재발급 (POST /auth/refresh, API 30)
     * 쿠키로 받은 리프레시 토큰을 교체하고, 새 액세스 토큰을 발급
     * 회원 정보(역할)은 토큰이 아니라 DB에서 다시 읽음 -> 역할이 바뀌었으면 바로 반영
     * 쿠키가 없거나, DB에 없거나, 만료됐거나, 회원이 없다면 INVALID_REFRESH_TOKEN
     */
    @Transactional
    public LoginResult refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }

        RefreshTokenService.Rotation rotation = refreshTokenService.rotation(rawRefreshToken);
        User user = userRepository.findById(rotation.userId())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN));

        String accessToken = jwtProvider.createAccessToken(user.getId(), user.getRole());
        long expiresIn = jwtProperties.accessTokenValidity().toSeconds();
        return new LoginResult(accessToken, rotation.newRawToken(), expiresIn);
    }

    /**
     * 로그아웃 (POST /auth/logout, API 31)
     * 쿠키로 받은 리프레시 토큰을 DB에서 지움 -> 이 토큰으로는 더 이상 재발급 불가
     * 쿠키가 없으면 지울 게 없으니 그냥 끝냄
     * 액세스 토큰은 서버에 저장하지 않아서 지울 필요 X -> 프론트가 버리고, 30분 뒤 만료됨
     */
    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshTokenService.revoke(rawRefreshToken);
    }

    /**
     * 로그인 결과 (서비스 -> 컨트롤러)
     * 컨트롤러가 accessToken.expiresIn은 본문에, refreshToken은 쿠키에 나눠 담음
     */
    public record LoginResult(String accessToken, String refreshToken, long expiresIn) {}
}
