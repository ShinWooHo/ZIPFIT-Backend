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

    @Column(name = "sh_pdf_sha256", length = 64) // SH에서 업로드한 PDF 원본을 식별
    private String shPdfSha256; // 원본 바이트가 같은 PDF를 중복 검사할 때 사용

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

    // 위 생성자 코드 쓰이는곳은 없어보이는데 일단 그냥 냅둠 ( 병욱이가 만든  private NoticeFile 생성자 확인 필요)
    public static NoticeFile forShUpload(Notice notice, String fileName, String serverPath, String sha256) { // SH 업로드용 첨부파일 정보를 생성
        return forShPdf(notice, fileName, serverPath, sha256, null);
    }

    public static NoticeFile forShPdf(Notice notice, String fileName, String serverPath, String sha256, String fileUrl) {
        NoticeFile noticeFile = new NoticeFile(notice, "PDF", fileName, fileUrl);
        noticeFile.serverPath = serverPath; // 서버에 실제로 저장한 PDF 경로를 기록
        noticeFile.shPdfSha256 = sha256; // 동일한 PDF가 동시에 등록돼도 DB에서 중복을 막음
        return noticeFile; // Repository가 저장할 첨부파일 객체를 반환
    }

    public void markDownloaded(String serverPath, LocalDate deleteAfter) { // 서버에 받아둔 경로와 삭제 예정일을 기록
        this.serverPath = serverPath;
        this.deleteAfter = deleteAfter;
    }
}
