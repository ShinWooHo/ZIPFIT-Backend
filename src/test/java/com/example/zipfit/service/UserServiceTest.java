package com.example.zipfit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import com.example.zipfit.constant.MaritalStatus;
import com.example.zipfit.domain.NotificationInterest;
import com.example.zipfit.domain.User;
import com.example.zipfit.dto.notification.NotificationInterestRequestDto;
import com.example.zipfit.dto.user.ChangePasswordRequestDto;
import com.example.zipfit.dto.user.MyAccountResponseDto;
import com.example.zipfit.dto.user.UpdateMyAccountRequestDto;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.NotificationInterestRepository;
import com.example.zipfit.repository.NotificationSettingRepository;
import com.example.zipfit.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class UserServiceTest { // 내 계정 정보 조회 · 수정 · 비밀번호 변경 (DB 없이 가짜 객체로)

    private UserRepository userRepository;
    private NotificationInterestRepository notificationInterestRepository;
    private PasswordEncoder passwordEncoder;
    private RefreshTokenService refreshTokenService;
    private UserService userService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        notificationInterestRepository = mock(NotificationInterestRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        refreshTokenService = mock(RefreshTokenService.class);
        userService = new UserService(userRepository, passwordEncoder,
                notificationInterestRepository, mock(NotificationSettingRepository.class), refreshTokenService);
    }

    // 테스트용 회원 (비밀번호 해시는 '옛 해시')
    private static User user(String name, MaritalStatus status, LocalDate marriageDate) {
        return User.builder()
                .email("a@example.com")
                .passwordHash("옛 해시")
                .name(name)
                .maritalStatus(status)
                .marriageDate(marriageDate)
                .build();
    }

    // ---------- 조회 ----------

    @Test
    void 내_계정_정보는_이메일_이름_혼인_여부_혼인일을_돌려준다() {
        when(userRepository.findById(7L))
                .thenReturn(Optional.of(user("홍길동", MaritalStatus.MARRIED, LocalDate.of(2025, 3, 1))));

        MyAccountResponseDto account = userService.getMyAccount(7L);

        assertEquals("a@example.com", account.email());
        assertEquals("홍길동", account.name());
        assertEquals(MaritalStatus.MARRIED, account.maritalStatus());
        assertEquals(LocalDate.of(2025, 3, 1), account.marriageDate());
    }

    @Test
    void 이름을_비워_가입했으면_이름은_null이다() {
        when(userRepository.findById(8L)).thenReturn(Optional.of(user(null, MaritalStatus.SINGLE, null)));

        MyAccountResponseDto account = userService.getMyAccount(8L);

        assertNull(account.name());
        assertNull(account.marriageDate());
    }

    @Test
    void 회원이_없으면_USER_NOT_FOUND() {
        when(userRepository.findById(9L)).thenReturn(Optional.empty());

        BusinessException failure = assertThrows(BusinessException.class, () -> userService.getMyAccount(9L));

        assertEquals(ErrorCode.USER_NOT_FOUND, failure.getErrorCode());
    }

    // ---------- 수정 ----------

    @Test
    void 이름과_혼인_여부_혼인일을_바꾼다() {
        User saved = user(null, MaritalStatus.ENGAGED, null);
        when(userRepository.findById(7L)).thenReturn(Optional.of(saved));

        MyAccountResponseDto account = userService.updateMyAccount(7L,
                new UpdateMyAccountRequestDto("  홍길동  ", MaritalStatus.MARRIED, LocalDate.of(2026, 10, 3)));

        assertEquals("홍길동", account.name()); // 앞뒤 공백 제거
        assertEquals(MaritalStatus.MARRIED, account.maritalStatus());
        assertEquals(LocalDate.of(2026, 10, 3), account.marriageDate());
        assertEquals(MaritalStatus.MARRIED, saved.getMaritalStatus()); // 엔티티도 바뀜 → 트랜잭션 끝에 UPDATE
        assertEquals("a@example.com", saved.getEmail());               // 이메일은 그대로
    }

    @Test
    void 기혼이_아니면_혼인일을_지우고_이름이_비면_null로_둔다() {
        User saved = user("홍길동", MaritalStatus.MARRIED, LocalDate.of(2025, 3, 1));
        when(userRepository.findById(7L)).thenReturn(Optional.of(saved));

        MyAccountResponseDto account = userService.updateMyAccount(7L,
                new UpdateMyAccountRequestDto("   ", MaritalStatus.SINGLE, LocalDate.of(2025, 3, 1)));

        assertNull(account.name());
        assertNull(account.marriageDate());
        assertNull(saved.getMarriageDate());
    }

    @Test
    void 기혼인데_혼인일이_없으면_MARRIAGE_DATE_REQUIRED() {
        User saved = user("홍길동", MaritalStatus.SINGLE, null);
        when(userRepository.findById(7L)).thenReturn(Optional.of(saved));

        BusinessException failure = assertThrows(BusinessException.class, () -> userService.updateMyAccount(7L,
                new UpdateMyAccountRequestDto("홍길동", MaritalStatus.MARRIED, null)));

        assertEquals(ErrorCode.MARRIAGE_DATE_REQUIRED, failure.getErrorCode());
        assertEquals(MaritalStatus.SINGLE, saved.getMaritalStatus()); // 오류면 아무것도 안 바뀜
    }

    // ---------- 비밀번호 변경 ----------

    @Test
    void 현재_비밀번호가_맞으면_새_비밀번호로_바꾸고_모든_기기를_로그아웃한다() {
        User saved = user("홍길동", MaritalStatus.SINGLE, null);
        when(userRepository.findById(7L)).thenReturn(Optional.of(saved));
        when(passwordEncoder.matches("현재비밀번호1", "옛 해시")).thenReturn(true);
        when(passwordEncoder.encode("새비밀번호123")).thenReturn("새 해시");

        userService.changePassword(7L, new ChangePasswordRequestDto("현재비밀번호1", "새비밀번호123"));

        assertEquals("새 해시", saved.getPasswordHash()); // 원문이 아니라 암호화한 값으로 저장
        verify(refreshTokenService).revokeAll(7L);
    }

    @Test
    void 현재_비밀번호가_틀리면_CURRENT_PASSWORD_MISMATCH이고_아무것도_안_바뀐다() {
        User saved = user("홍길동", MaritalStatus.SINGLE, null);
        when(userRepository.findById(7L)).thenReturn(Optional.of(saved));
        when(passwordEncoder.matches("틀린비밀번호", "옛 해시")).thenReturn(false);

        BusinessException failure = assertThrows(BusinessException.class, () -> userService.changePassword(7L,
                new ChangePasswordRequestDto("틀린비밀번호", "새비밀번호123")));

        assertEquals(ErrorCode.CURRENT_PASSWORD_MISMATCH, failure.getErrorCode());
        assertEquals("옛 해시", saved.getPasswordHash());
        verify(refreshTokenService, never()).revokeAll(anyLong());
    }

    @Test
    void 새_비밀번호가_현재와_같으면_SAME_PASSWORD이고_로그아웃하지_않는다() {
        User saved = user("홍길동", MaritalStatus.SINGLE, null);

        when(userRepository.findById(7L)).thenReturn(Optional.of(saved));
        when(passwordEncoder.matches("현재비밀번호1", "옛 해시")).thenReturn(true);

        BusinessException failure = assertThrows(BusinessException.class, () ->
                userService.changePassword(7L, new ChangePasswordRequestDto("현재비밀번호1", "현재비밀번호1")));

        assertEquals(ErrorCode.SAME_PASSWORD, failure.getErrorCode());
        assertEquals("옛 해시", saved.getPasswordHash());
        verify(refreshTokenService, never()).revokeAll(anyLong());
    }

    @Test
    void 관심_지역을_표준_지역명으로_저장한다() {
        when(notificationInterestRepository.findByUserId(7L)).thenReturn(List.of());
        when(notificationInterestRepository.save(any(NotificationInterest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var result = userService.registerInterest(7L, new NotificationInterestRequestDto("경기도", null));

        assertEquals("경기", result.region());
        assertNull(result.supplyType());
    }

    @Test
    void 전체_지역_선택값은_ALL로_저장하고_공급_유형은_화면_값을_유지한다() {
        when(notificationInterestRepository.findByUserId(7L)).thenReturn(List.of());
        when(notificationInterestRepository.save(any(NotificationInterest.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var region = userService.registerInterest(7L, new NotificationInterestRequestDto("ALL", null));
        var supplyType = userService.registerInterest(7L,
                new NotificationInterestRequestDto(null, "  국민임대  "));

        assertEquals("ALL", region.region());
        assertNull(region.supplyType());
        assertNull(supplyType.region());
        assertEquals("국민임대", supplyType.supplyType());
    }

    @Test
    void 지역과_유형을_동시에_보내면_관심_조건_오류를_반환한다() {
        BusinessException failure = assertThrows(BusinessException.class,
                () -> userService.registerInterest(7L, new NotificationInterestRequestDto("경기", "행복주택")));

        assertEquals(ErrorCode.INVALID_NOTIFICATION_INTEREST, failure.getErrorCode());
        verify(notificationInterestRepository, never()).save(any(NotificationInterest.class));
    }

    @Test
    void 공급_유형이_40자를_넘으면_관심_조건_오류를_반환하고_저장하지_않는다() {
        BusinessException failure = assertThrows(BusinessException.class, () ->
                userService.registerInterest(7L, new NotificationInterestRequestDto(null, "가".repeat(41))));

        assertEquals(ErrorCode.INVALID_NOTIFICATION_INTEREST, failure.getErrorCode());
        verify(notificationInterestRepository, never()).save(any());
    }
}