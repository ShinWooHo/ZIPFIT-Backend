package com.example.zipfit.service;

import com.example.zipfit.domain.NoticeFile;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.NoticeFileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NoticePdfServiceTest {

    private final NoticeFileRepository repository = mock(NoticeFileRepository.class);
    private final NoticePdfService service = new NoticePdfService(repository);

    @TempDir
    Path dir;

    // 서버에 실제로 있는 PDF 파일과 그 첨부 정보를 만든다
    private NoticeFile file(long id, String role, String name, boolean onDisk) throws IOException {
        Path path = dir.resolve("f" + id + ".pdf");
        if (onDisk) Files.writeString(path, "%PDF-1.7");
        NoticeFile file = NoticeFile.builder().fileRole(role).fileName(name).build();
        file.markDownloaded(path.toString(), null);
        ReflectionTestUtils.setField(file, "id", id);
        return file;
    }

    @Test
    void SH는_관리자가_올린_PDF를_준다() throws IOException {
        when(repository.findByNoticeIdOrderByIdAsc(103L)).thenReturn(List.of(file(1, "PDF", "공고문.pdf", true)));

        var pdf = service.find(103L);

        assertThat(pdf.path()).isEqualTo(dir.resolve("f1.pdf"));
        assertThat(pdf.fileName()).isEqualTo("공고문.pdf");
    }

    @Test
    void LH는_추출과_같은_규칙으로_요약본이_아닌_정정공고문을_고른다() throws IOException {
        when(repository.findByNoticeIdOrderByIdAsc(69L)).thenReturn(List.of(
                file(1, "공고문(PDF)", "공고문.pdf", true),
                file(2, "공고문(PDF)", "공고문_요약.pdf", true),
                file(3, "정정공고문(PDF)", "정정공고문.pdf", true),
                file(4, "첨부(HWP)", "공고문.hwp", true)));

        assertThat(service.find(69L).fileName()).isEqualTo("정정공고문.pdf");
    }

    @Test
    void 서버에_파일이_없으면_찾을_수_없다고_한다() throws IOException {
        when(repository.findByNoticeIdOrderByIdAsc(5L)).thenReturn(List.of(file(1, "PDF", "공고문.pdf", false)));
        when(repository.findByNoticeIdOrderByIdAsc(6L)).thenReturn(List.of());

        for (long noticeId : new long[]{5L, 6L}) {
            assertThatThrownBy(() -> service.find(noticeId))
                    .isInstanceOfSatisfying(BusinessException.class,
                            error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOTICE_PDF_NOT_FOUND));
        }
    }
}
