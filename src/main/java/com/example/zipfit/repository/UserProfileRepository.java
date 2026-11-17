package com.example.zipfit.repository;

import com.example.zipfit.domain.UserProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * 내 추가 정보 저장소
 * PK가 회원 번호라서 findById(회원 번호)로 바로 찾음
 */
@Repository
public interface UserProfileRepository extends JpaRepository<UserProfile, Long> {
}
