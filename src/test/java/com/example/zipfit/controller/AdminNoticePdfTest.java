package com.example.zipfit.controller;

import com.example.zipfit.repository.NoticeExtractRepository;
import com.example.zipfit.repository.NoticeFileRepository;
import com.example.zipfit.repository.NoticeRepository;
import com.example.zipfit.service.NoticePdfService;
import com.example.zipfit.service.NoticePdfService.NoticePdf;
import com.example.zipfit.service.NoticeRuleReviewService;
import com.example.zipfit.service.ShNoticeUploadService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.hamcrest.Matchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// AdminController의 공고문 PDF 보기 (GET /admin/notices/{noticeId}/pdf)
class AdminNoticePdfTest {

    @TempDir
    Path dir;

    @Test
    void 공고문_PDF를_브라우저에서_열리게_보낸다() throws Exception {
        Path pdf = Files.writeString(dir.resolve("sh.pdf"), "%PDF-1.7 test");
        var pdfService = mock(NoticePdfService.class);
        when(pdfService.find(103L)).thenReturn(new NoticePdf(pdf, "공고문.pdf"));
        var controller = new AdminController(mock(ShNoticeUploadService.class), mock(NoticeFileRepository.class),
                mock(NoticeRepository.class), mock(NoticeExtractRepository.class), mock(NoticeRuleReviewService.class),
                pdfService);
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();

        mvc.perform(get("/admin/notices/103/pdf"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", startsWith("inline"))) // 내려받기 말고 화면에서 열기
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().bytes(Files.readAllBytes(pdf)));
    }
}
