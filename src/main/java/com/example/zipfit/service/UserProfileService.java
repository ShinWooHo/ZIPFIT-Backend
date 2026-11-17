package com.example.zipfit.service;

import com.example.zipfit.domain.UserProfile;
import com.example.zipfit.dto.user.ProfileDataDto;
import com.example.zipfit.repository.UserProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserProfileService {

    private final UserProfileRepository userProfileRepository;

    public ProfileDataDto getProfile(Long userId) {
        return userProfileRepository.findById(userId)
                .map(ProfileDataDto::from)
                .orElse(null);
    }

    @Transactional
    public void saveProfile(Long userId, ProfileDataDto data) {
        userProfileRepository.findById(userId)
                .ifPresentOrElse(
                        profile -> profile.update(data),
                        () ->
                                userProfileRepository.save(UserProfile.create(userId, data))
                );
    }
}
