package com.example.zipfit.repository;

import com.example.zipfit.domain.Notice;
import com.example.zipfit.domain.NoticeFile;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NoticeFileRepository extends JpaRepository<NoticeFile, Long> {

    // 같은 공고에 같은 주소의 파일이 이미 있는지 (중복 저장 방지)
    boolean existsByNoticeAndFileUrl(Notice notice, String fileUrl);
}