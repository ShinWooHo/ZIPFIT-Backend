package com.example.zipfit.service;

import com.example.zipfit.dto.notification.UpdateNotificationSettingRequestDto;
import com.example.zipfit.dto.notification.NotificationInterestRequestDto;
import com.example.zipfit.dto.notification.NotificationInterestResponseDto;
import com.example.zipfit.dto.user.ChangePasswordRequestDto;
import com.example.zipfit.dto.user.MyAccountResponseDto;
import com.example.zipfit.dto.user.UpdateMyAccountRequestDto;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.dto.auth.SignupRequestDto;
import com.example.zipfit.domain.NotificationInterest;
import com.example.zipfit.domain.NotificationSetting;
import com.example.zipfit.domain.User;
import com.example.zipfit.constant.MaritalStatus;
import com.example.zipfit.constant.RegionCatalog;
import com.example.zipfit.repository.NotificationInterestRepository;
import com.example.zipfit.repository.NotificationSettingRepository;
import com.example.zipfit.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 회원 관련 로직
 * 지금은 (회원가입)만 있음.
 * 내 정보 조회, 수정, 탈퇴도 추가될 예정.
 *
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder; // 비밀번호 암호화
    private final NotificationInterestRepository notificationInterestRepository;
    private final NotificationSettingRepository notificationSettingRepository;
    private final RefreshTokenService refreshTokenService;

    // notification_interest.supply_type 칸의 길이
    private static final int SUPPLY_TYPE_MAX_LENGTH = 40;

    /**
     * 회원가입 (POST /auth/signup, API 27)
     * 이메일 중복, 기혼인데 혼인일 없음 -> 예외
     * 중간에 예외 발생 시 저장 취소
     */
    @Transactional
    public Long signup(SignupRequestDto request) {
        // 이메일이 이미 존재할 경우 이메일 존재 메시지 발생
        if(userRepository.existsByEmail(request.email())) {
            throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
        }

        // 혼인여부가 기혼이고 혼인일이 비어있다면 혼인일을 입력하라는 에러 메시지 발생
        if(request.maritalStatus() == MaritalStatus.MARRIED && request.marriageDate() == null) {
            throw new BusinessException(ErrorCode.MARRIAGE_DATE_REQUIRED);
        }

        // 기혼이 아닌 경우 혼인일 저장하지 않음
        LocalDate marriageDate;
        if(request.maritalStatus() == MaritalStatus.MARRIED) {
            marriageDate = request.marriageDate();
        } else {
            marriageDate = null;
        }

        // 이름이 비었거나 공백뿐이면 null, 아니면 앞뒤 공백 제거
        String name;
        if(request.name() == null || request.name().isBlank()) {
            name = null;
        } else {
            name = request.name().trim();
        }

        // 비밀번호 암호화
        String passwordHash = passwordEncoder.encode(request.password());

        // 회원 만들기
        User user = User.builder()
                .email(request.email())
                .passwordHash(passwordHash)
                .name(name)
                .maritalStatus(request.maritalStatus())
                .marriageDate(marriageDate)
                .privacyConsentAt(LocalDateTime.now())
                .build();

        // 저장 후 DB에서 붙은 회원 번호 리턴
        userRepository.save(user);
        // 알림 설정도 같이 저장 (이메일로 받음. 체크 안했으면 알림 꺼짐)
        NotificationSetting notificationSetting = NotificationSetting.createForSignup(user.getId(), user.getEmail(), Boolean.TRUE.equals(request.notificationAgreed()));
        // 알림 설정 저장
        notificationSettingRepository.save(notificationSetting);
        // 새로 만든 회원 번호 리턴
        return user.getId();
    }
    @Transactional
    public UpdateNotificationSettingRequestDto getNotificationSetting(Long userId) {
        NotificationSetting setting = notificationSettingRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_SETTING_NOT_FOUND));
        return new UpdateNotificationSettingRequestDto(
                setting.getNewNoticeYn(),
                setting.getRecommendYn(),
                setting.getChannel(),
                setting.getContact(),
                setting.getConsentAt()
        );
    }

    @Transactional
    public UpdateNotificationSettingRequestDto updateNotificationSetting(
            Long userId, UpdateNotificationSettingRequestDto request) {
        NotificationSetting setting = notificationSettingRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_SETTING_NOT_FOUND));
        setting.updateSettings(request.newNoticeYn(), request.recommendYn());
        // 반환값으로 수정 후 상태 리턴
        return new UpdateNotificationSettingRequestDto(
                setting.getNewNoticeYn(),
                setting.getRecommendYn(),
                setting.getChannel(),
                setting.getContact(),
                setting.getConsentAt()
        );
    }

    /**
     * 내 계정 정보 조회 (GET /users/me)
     * my 화면 '계정' 구역에 이메일 · 이름 · 혼인 여부 · 혼인일을 보여 주려고
     * 토큰은 살아 있는데 그 사이 탈퇴한 경우처럼 회원이 없으면 404 USER_NOT_FOUND
     */
    public MyAccountResponseDto getMyAccount(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        return MyAccountResponseDto.from(user);
    }

    /**
     * 내 계정 정보 수정 (PUT /users/me)
     * 이름 · 혼인 여부 · 혼인일만 바꿈 (이메일은 로그인 아이디라 못 바꿈)
     * 규칙은 회원가입과 같음: 기혼인데 혼인일 없음 -> MARRIAGE_DATE_REQUIRED, 기혼이 아니면 혼인일은 비움, 이름이 비면 null
     * 혼인 여부는 판정(신혼부부 공고)에 바로 쓰임
     */
    @Transactional
    public MyAccountResponseDto updateMyAccount(Long userId, UpdateMyAccountRequestDto request) {
        User user = userRepository.findById(userId).orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));

        // 기혼인데 혼인일이 없으면 오류
        if (request.maritalStatus() == MaritalStatus.MARRIED && request.marriageDate() == null) {
            throw new BusinessException(ErrorCode.MARRIAGE_DATE_REQUIRED);
        }

        // 기혼이 아니면 혼인일은 저장하지 않음 (예: 기혼 -> 미혼으로 고치면 옛 혼인일도 지움)
        LocalDate marriageDate = request.maritalStatus() == MaritalStatus.MARRIED ? request.marriageDate() : null;
        // 이름이 비었거나 공백뿐이면 null, 아니면 앞뒤 공백 제거
        String name = (request.name() == null || request.name().isBlank()) ? null : request.name().trim();

        // save()를 안 불러도, 트랜잭션이 끝날 때 JPA가 바뀐 칸을 찾아 UPDATE 해줌 (변경 감지)
        user.updateAccount(name, request.maritalStatus(), marriageDate);

        return MyAccountResponseDto.from(user);
    }

    /**
     * 비밀번호 변경 (PUT /users/me/password)
     * 1. 현재 비밀번호가 맞는지 BCrypt로 비교 -> 틀리면 CURRENT_PASSWORD_MISMATCH
     * 2. 새 비밀번호를 암호화해서 저장
     * 3. 이 회원의 리프레시 토큰을 모두 지움 -> 다른 기기도 로그아웃(비밀번호가 새서 남이 로그인해 둔 곳까지)
     * 이미 받은 액세스 토큰은 서버가 못 없애서 최대 30분은 살아 있음 -> 프론트가 바로 지우고 로그인 화면으로 보냄
     */
    @Transactional
    public void changePassword(Long userId, ChangePasswordRequestDto request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new
                        BusinessException(ErrorCode.USER_NOT_FOUND));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.CURRENT_PASSWORD_MISMATCH);
        }

        // 지금 쓰는 비밀번호와 같으면 바꾼 게 아니므로 막음 (모든 기기 로그아웃도 하지 않음)
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.SAME_PASSWORD);
        }

        user.changePassword(passwordEncoder.encode(request.newPassword()));
        refreshTokenService.revokeAll(userId);
    }

    /**
     * 이메일 중복 확인 (GET /auth/check-email, API 28)
     * 이미 가입된 이메일이면 예외, 아니면 사용 가능
     */
    public void checkEmail(String email) {
        if (userRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
        }
    }

    public List<NotificationInterestResponseDto> getInterests(Long userId) {
        return notificationInterestRepository.findByUserId(userId).stream()
                .map(interest -> new NotificationInterestResponseDto(
                        interest.getInterestId(), interest.getRegion(), interest.getSupplyType()))
                .toList();
    }

    @Transactional
    public NotificationInterestResponseDto registerInterest(Long userId, NotificationInterestRequestDto request) {
        String region = request.region() == null || request.region().isBlank() ? null : request.region().strip();
        String supplyType = request.supplyType() == null || request.supplyType().isBlank()
                ? null : request.supplyType().strip();
        if ((region == null) == (supplyType == null)) {
            throw new BusinessException(ErrorCode.INVALID_NOTIFICATION_INTEREST);
        }
        // 공급 유형은 DB칸이 40자이다. 더 길면 저장할 때 오류(500)가 나므로 먼저 400으로 거절한다.
        if (supplyType != null && supplyType.length() > SUPPLY_TYPE_MAX_LENGTH) {
            throw new BusinessException(ErrorCode.INVALID_NOTIFICATION_INTEREST);
        }
        if (region != null) {
            region = RegionCatalog.canonicalName(region);
            if (region == null) {
                throw new BusinessException(ErrorCode.INVALID_NOTIFICATION_INTEREST);
            }
        }

        String selectedRegion = region;
        String selectedSupplyType = supplyType;
        boolean alreadyExists = notificationInterestRepository.findByUserId(userId).stream()
                .anyMatch(interest -> Objects.equals(interest.getRegion(), selectedRegion)
                        && Objects.equals(interest.getSupplyType(), selectedSupplyType));
        if (alreadyExists) {
            throw new BusinessException(ErrorCode.DUPLICATE_NOTIFICATION_INTEREST);
        }

        NotificationInterest interest = selectedRegion != null
                ? NotificationInterest.createRegion(userId, selectedRegion)
                : NotificationInterest.createSupplyType(userId, selectedSupplyType);
        NotificationInterest saved = notificationInterestRepository.save(interest);
        return new NotificationInterestResponseDto(saved.getInterestId(), saved.getRegion(), saved.getSupplyType());
    }

    @Transactional
    public void deleteInterest(Long userId, Long interestId) {
        NotificationInterest interest = notificationInterestRepository.findById(interestId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INTEREST_NOT_FOUND));
        if (!interest.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        notificationInterestRepository.delete(interest);
    }

    @Transactional
    public void withdraw(Long userId) {
        userRepository.deleteById(userId);
    }
}
