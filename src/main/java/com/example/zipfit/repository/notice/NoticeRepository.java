package com.example.zipfit.repository.notice;

import com.example.zipfit.entity.Notice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 공고(notice 표) DB 접근
 JpaRepository<Notice, Long>: Notice 엔티티, PK(id) 타입은 Long
 save(), findById(), findAll() 등 기본 기능은 자동으로 제공됨.
 */
@Repository
public interface NoticeRepository extends JpaRepository<Notice, Long> {
    // LH 공고 식별번호로 찾기. 이미 수집한 공고인지 확인할 때 씀.
    Optional<Notice> findByPanId(String panId);
}
