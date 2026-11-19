package com.example.zipfit.service;

import com.example.zipfit.dto.notification.UpdateNotificationSettingRequestDto;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.dto.auth.SignupRequestDto;
import com.example.zipfit.domain.NotificationSetting;
import com.example.zipfit.domain.User;
import com.example.zipfit.constant.MaritalStatus;
import com.example.zipfit.repository.NotificationSettingRepository;
import com.example.zipfit.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.LocalDateTime;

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
    private final NotificationSettingRepository notificationSettingRepository;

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
        NotificationSetting notificationSetting = NotificationSetting.createForSignup(user.getId(), user.getEmail(), request.notificationAgreed());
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
     * 이메일 중복 확인 (GET /auth/check-email, API 28)
     * 이미 가입된 이메일이면 예외, 아니면 사용 가능
     */
    public void checkEmail(String email) {
        if (userRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
        }
    }

    @Transactional
    public void withdraw(Long userId) {
        userRepository.deleteById(userId);
    }
}
