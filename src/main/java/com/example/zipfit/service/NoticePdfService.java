package com.example.zipfit.service;

import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.NoticeFileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;

// 관리자 검수 화면에서 볼 공고문 PDF를 고른다.
// SH는 관리자가 올린 PDF, LH는 수집 때 내려받은 공고문 PDF. 여러 개면 AI 추출과 같은 규칙(요약본 아닌 것 > 정정공고문 > 나중 것)으로 하나를 고른다.
@Service
@RequiredArgsConstructor
public class NoticePdfService {

    private final NoticeFileRepository noticeFileRepository;

    public NoticePdf find(long noticeId) {
        return noticeFileRepository.findByNoticeIdOrderByIdAsc(noticeId).stream()
                .filter(file -> file.getServerPath() != null && isPdf(file.getFileRole()))
                .reduce(NoticeExtractJob::better)
                .map(file -> new NoticePdf(Path.of(file.getServerPath()), file.getFileName()))
                .filter(pdf -> Files.isRegularFile(pdf.path())) // DB에는 있는데 서버 파일이 지워졌으면 없는 것으로 본다
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTICE_PDF_NOT_FOUND));
    }

    // SH 업로드는 'PDF', LH는 '공고문(PDF)' · '정정공고문(PDF)'
    private static boolean isPdf(String fileRole) {
        return "PDF".equals(fileRole) || LhNoticeFileDownloadService.PDF_ROLES.contains(fileRole);
    }

    // 서버에 저장한 PDF 경로와 화면에 보여 줄 파일 이름
    public record NoticePdf(Path path, String fileName) {}
}
