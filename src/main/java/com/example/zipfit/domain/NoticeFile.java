package com.example.zipfit.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 공고 첨부파일 (notice_file)
 LH 상세 API의 dsAhflInfo 블록에서 받은 첨부파일 한 개.
 */
@Entity
@Table(name = "notice_file")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // JPA용 빈 생성자
public class NoticeFile {

    // 파일 번호. DB가 자동으로 붙임
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "file_id")
    private Long id;

    // 이 파일이 속한 공고. 여러 파일 → 공고 하나
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "notice_id")
    private Notice notice;

    // 파일 종류 (예: 공고문(PDF))
    @Column(name = "file_role", length = 30)
    private String fileRole;

    // 파일 이름
    @Column(name = "file_name", length = 300)
    private String fileName;

    // LH 다운로드 주소
    @Column(name = "file_url", length = 500)
    private String fileUrl;

    // 우리 서버에 받아둔 경로. 다운로드 기능 만들 때 채움
    @Column(name = "server_path", length = 500)
    private String serverPath;

    // 삭제 예정일 (마감 후 1년). 다운로드 기능 만들 때 채움
    @Column(name = "delete_after")
    private LocalDate deleteAfter;

    @Builder
    private NoticeFile(Notice notice, String fileRole, String fileName, String fileUrl) {
        this.notice = notice;
        this.fileRole = fileRole;
        this.fileName = fileName;
        this.fileUrl = fileUrl;
    }
}