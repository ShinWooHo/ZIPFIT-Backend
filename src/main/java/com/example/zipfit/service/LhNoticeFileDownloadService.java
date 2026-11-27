package com.example.zipfit.service;

import com.example.zipfit.client.LhApiClient;
import com.example.zipfit.domain.Notice;
import com.example.zipfit.domain.NoticeFile;
import com.example.zipfit.repository.NoticeFileRepository;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.PageRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

@Service
@RequiredArgsConstructor
public class LhNoticeFileDownloadService {// lh 첨부 pdf를 서버 폴더에 받는 서비스
    @Value("${zipfit.lh-file-download.directory:./data/private/lh-notice-files}") // 설정값이 없으면 기본폴더
    private String downloadDirectory;

    private final LhApiClient lhApiClient; // lh 파일요청을 apiclient에 맡김

    private final NoticeFileRepository noticeFileRepository; // 받을 대상 조회 및 기록

    public static final List<String> PDF_ROLES = List.of("공고문(PDF)", "정정공고문(PDF)");// db에 있는 공고문 종류
    public static final List<String> HOUSING_TYPES = List.of("05", "06", "13", "39"); // 토지(01)·상가(22) 제외

    //앞은 %PDF, 끝 1KB안에는 %%EOF가 있어야 온전한 PDF로 봄
    private boolean isCompletePdf(byte[] bytes) {
        if (bytes == null || bytes.length < 10) {
            return false;
        }
        String head = new String(bytes, 0, 5, StandardCharsets.ISO_8859_1);

        int tailStart = Math.max(0, bytes.length - 1024);
        String tail = new String(bytes, tailStart, bytes.length - tailStart, StandardCharsets.ISO_8859_1);
        return head.equals("%PDF-") && tail.contains("%%EOF");
    }

    // 검사를 통과한 pdf만 폴더에 저장하고 저장경로 반환
    private Path savePdf(byte[] bytes) throws IOException {
        if (!isCompletePdf(bytes)) {
            throw new IllegalArgumentException("완전한 pdf가 아닙니다.");
        }
        Path directory = Path.of(downloadDirectory).toAbsolutePath().normalize(); // 저장폴더르 절대경로로 설정

        Files.createDirectories(directory); // 폴더 없으면 생성

        Path stored = Files.createTempFile(directory, "lh-notice-", ".pdf"); // 파일명 겹치지않게 생성

        Files.write(stored, bytes);
        return stored;
    }

    // afterId 다음 번호부터 lh pdf를 limit건 받고, 마지막으로 본 파일 번호를 반환
    @Transactional
    public long downloadPending(List<String> types, long afterId, int limit){
        return download(noticeFileRepository.findLhPdfsToDownload(
                types, PDF_ROLES, afterId, PageRequest.of(0, limit)), afterId);
    }

    // 판정 대상 유형(국민임대·행복주택·매입임대 등)의 pdf만 afterId 다음 번호부터 limit건 받음
    @Transactional
    public long downloadPendingTargets(long afterId, int limit){
        return download(noticeFileRepository.findLhPdfsToDownloadByAisTypes(
                NoticeExtractRunner.TARGET_AIS_TYPES, PDF_ROLES, afterId, PageRequest.of(0, limit)), afterId);
    }

    // 고른 파일을 차례로 받고, 마지막으로 본 파일 번호를 반환
    private long download(List<NoticeFile> files, long afterId){
        long lastId = afterId;
        for(NoticeFile file: files){
            lastId = file.getId(); // 실패해도 다음 호출은 이 번호 다음부터
            try{
                Path stored = savePdf(lhApiClient.downloadFile(file.getFileUrl()));
                file.markDownloaded(stored.toString(), deleteAfterOf(file.getNotice()));
            }
            catch (Exception e){ // 한 건이 실패해도 나머지는 계속 받음
                System.out.println("==== PDF 받기 실패 file_id ="
                        + file.getId() + ": " + e.getClass().getSimpleName() + " =====");
            }
        }
        return lastId;
    }

    //마감일 + 1냔, 마감일이 없으면 api #5 추출로 채운 뒤 계산
    private LocalDate deleteAfterOf(Notice notice){
        if(notice.getApplyEndDate() == null) {
            return null;
        }
        return notice.getApplyEndDate().toLocalDate().plusYears(1);
    }
}

