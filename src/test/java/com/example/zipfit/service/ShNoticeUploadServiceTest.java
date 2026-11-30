package com.example.zipfit.service;

import com.example.zipfit.constant.NoticeExtractStatus;
import com.example.zipfit.domain.Notice;
import com.example.zipfit.domain.NoticeFile;
import com.example.zipfit.dto.ShNoticeMetadata;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.NoticeFileRepository;
import com.example.zipfit.repository.NoticeRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ShNoticeUploadServiceTest {

    private static final String TITLE = "SH 청년주택 입주자 모집";
    private static final ShNoticeMetadata EMPTY_METADATA =
            new ShNoticeMetadata(null, null, null, null, null, null, null, null, null, null, null,
                    null, null, null, null);
    private static final String DETAIL_URL = "https://www.i-sh.co.kr/main/view.do?multi_itm_seq=2&seq=310650";
    // 서비스가 검사하는 PDF 헤더와 원본 바이트 보관을 확인하기 위한 작은 테스트 데이터다.
    private static final byte[] PDF_BYTES = "%PDF-1.7\nSH notice\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);

    private final NoticeRepository noticeRepository = mock(NoticeRepository.class);
    private final NoticeFileRepository noticeFileRepository = mock(NoticeFileRepository.class);
    private final ShNoticeUploadService service = new ShNoticeUploadService(noticeRepository, noticeFileRepository);

    @TempDir
    Path tempDirectory;

    @BeforeEach
    void 테스트_준비() {
        ReflectionTestUtils.setField(service, "uploadDirectory", tempDirectory.toString());
        // 단위 테스트는 Spring 트랜잭션 프록시 없이 실행하므로 콜백 등록 환경을 직접 준비한다.
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void 테스트_정리() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            completeTransaction(TransactionSynchronization.STATUS_ROLLED_BACK);
        }
    }

    @Test
    void PDF_정상_등록() throws Exception {
        stubNoticeSave();
        String copiedUrl = "[" + DETAIL_URL + "](" + DETAIL_URL.replace("&", "\\&") + ")";

        var postDate = LocalDateTime.of(2026, 11, 30, 9, 0);
        var start = postDate.plusDays(3);
        var end = start.plusDays(1);
        when(noticeRepository.findById(12L))
                .thenReturn(java.util.Optional.of(Notice.builder().source("SH").build()));
        var metadata = new ShNoticeMetadata("국민임대", "서울특별시",
                postDate.minusDays(1), postDate, end.plusDays(1), start, end, "온라인",
                "정정공고중", true, 12L, "06", "07", "062", "03");
        Long noticeId = service.upload(pdf("공고문.pdf", PDF_BYTES), TITLE, copiedUrl, metadata);
        completeTransaction(TransactionSynchronization.STATUS_COMMITTED);

        ArgumentCaptor<Notice> notice = ArgumentCaptor.forClass(Notice.class);
        ArgumentCaptor<NoticeFile> file = ArgumentCaptor.forClass(NoticeFile.class);
        verify(noticeRepository).save(notice.capture());
        verify(noticeFileRepository).saveAndFlush(file.capture());

        assertThat(noticeId).isEqualTo(42L);
        assertThat(notice.getValue().getSource()).isEqualTo("SH");
        assertThat(notice.getValue().getDetailUrl()).isEqualTo(DETAIL_URL);
        assertThat(notice.getValue().getExtractStatus()).isEqualTo(NoticeExtractStatus.REVIEW_REQUIRED);
        assertThat(notice.getValue().getSupplyType()).isEqualTo(metadata.supplyType());
        assertThat(notice.getValue().getRegion()).isEqualTo(metadata.region());
        assertThat(notice.getValue().getNoticeDate()).isEqualTo(metadata.noticeDate());
        assertThat(notice.getValue().getPostDate()).isEqualTo(metadata.postDate());
        assertThat(notice.getValue().getCloseDate()).isEqualTo(metadata.closeDate());
        assertThat(notice.getValue().getApplyStartDate()).isEqualTo(start);
        assertThat(notice.getValue().getApplyEndDate()).isEqualTo(end);
        assertThat(notice.getValue().getApplyMethod()).isEqualTo(metadata.applyMethod());
        assertThat(notice.getValue().getStatus()).isEqualTo("정정공고중");
        assertThat(notice.getValue().getIsCorrection()).isTrue();
        assertThat(notice.getValue().getOriginalNoticeId()).isEqualTo(12L);
        assertThat(notice.getValue().getUppAisTpCd()).isEqualTo("06");
        assertThat(notice.getValue().getAisTpCd()).isEqualTo("07");
        assertThat(notice.getValue().getSplInfTpCd()).isEqualTo("062");
        assertThat(notice.getValue().getCcrCnntSysDsCd()).isEqualTo("03");
        assertThat(file.getValue().getNotice()).isSameAs(notice.getValue());
        assertThat(file.getValue().getFileName()).isEqualTo("공고문.pdf");
        assertThat(file.getValue().getShPdfSha256()).isEqualTo(sha256(PDF_BYTES));
        assertThat(Files.readAllBytes(Path.of(file.getValue().getServerPath()))).isEqualTo(PDF_BYTES);
    }

    @Test
    void 파일_누락_거절() {
        assertThatThrownBy(() -> service.upload(null, TITLE, DETAIL_URL, EMPTY_METADATA))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTICE_PDF_REQUIRED));
        verifyNoInteractions(noticeRepository, noticeFileRepository);
    }

    @Test
    void PDF_헤더_오류_거절() throws IOException {
        assertThatThrownBy(() -> service.upload(pdf("공고문.pdf", new byte[]{1, 2, 3}), TITLE, DETAIL_URL, EMPTY_METADATA))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.INVALID_NOTICE_PDF));
        assertThat(storedFiles()).isEmpty();
        verifyNoInteractions(noticeRepository, noticeFileRepository);
    }

    @Test
    void 이름만_바뀐_PDF_중복_거절() throws Exception {
        when(noticeFileRepository.existsByShPdfSha256(sha256(PDF_BYTES))).thenReturn(true);

        assertDuplicate("공고문 (1).pdf");
        completeTransaction(TransactionSynchronization.STATUS_ROLLED_BACK);

        verifyNoInteractions(noticeRepository);
        assertThat(storedFiles()).isEmpty();
    }

    @Test
    void 해시_없는_기존_PDF_중복_거절() throws IOException {
        Path legacyPdf = Files.write(tempDirectory.resolve("기존 공고문.pdf"), PDF_BYTES);
        when(noticeFileRepository.findLegacyShPdfPaths()).thenReturn(List.of(legacyPdf.toString()));

        assertDuplicate("공고문 (1).pdf");
        completeTransaction(TransactionSynchronization.STATUS_ROLLED_BACK);

        verifyNoInteractions(noticeRepository);
        assertThat(storedFiles()).containsExactly(legacyPdf);
    }

    @Test
    void 이름이_같고_내용이_다르면_등록() throws IOException {
        Path legacyPdf = Files.writeString(tempDirectory.resolve("공고문.pdf"), "%PDF-1.7\nold notice");
        when(noticeFileRepository.findLegacyShPdfPaths()).thenReturn(List.of(legacyPdf.toString()));
        stubNoticeSave();

        Long noticeId = service.upload(pdf("공고문.pdf", PDF_BYTES), TITLE, DETAIL_URL, EMPTY_METADATA);
        completeTransaction(TransactionSynchronization.STATUS_COMMITTED);

        assertThat(noticeId).isEqualTo(42L);
        assertThat(storedFiles()).hasSize(2).contains(legacyPdf);
    }

    @Test
    void 동시_중복_오류와_파일_정리() throws IOException {
        stubNoticeSave();
        // 두 요청이 선행 검사를 통과하고, 뒤 요청이 저장 단계에서 거절되는 상황을 흉내 낸다.
        when(noticeFileRepository.saveAndFlush(any(NoticeFile.class)))
                .thenThrow(new DataIntegrityViolationException("Duplicate entry for key 'uk_notice_file_sh_pdf_sha256'"));

        assertDuplicate("공고문.pdf");
        assertThat(storedFiles()).hasSize(1);

        completeTransaction(TransactionSynchronization.STATUS_ROLLED_BACK);

        assertThat(storedFiles()).isEmpty();
    }

    private void assertDuplicate(String fileName) {
        assertThatThrownBy(() -> service.upload(pdf(fileName, PDF_BYTES), TITLE, DETAIL_URL, EMPTY_METADATA))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_SH_NOTICE_PDF));
    }

    private void stubNoticeSave() {
        when(noticeRepository.save(any(Notice.class))).thenAnswer(invocation -> {
            Notice notice = invocation.getArgument(0);
            ReflectionTestUtils.setField(notice, "id", 42L); // DB가 새 공고 번호를 발급한 상황을 재현한다.
            return notice;
        });
    }

    private void completeTransaction(int status) {
        var callbacks = TransactionSynchronizationManager.getSynchronizations();
        TransactionSynchronizationManager.clearSynchronization();
        callbacks.forEach(callback -> callback.afterCompletion(status));
    }

    private List<Path> storedFiles() throws IOException {
        try (var files = Files.list(tempDirectory)) {
            return files.toList();
        }
    }

    private static MockMultipartFile pdf(String fileName, byte[] bytes) {
        return new MockMultipartFile("file", fileName, "application/pdf", bytes);
    }

    private static String sha256(byte[] bytes) throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }
}
