package com.example.zipfit.controller;

import com.example.zipfit.repository.NoticeExtractRepository;
import com.example.zipfit.repository.NoticeFileRepository;
import com.example.zipfit.repository.NoticeRepository;
import com.example.zipfit.service.NoticePdfService;
import com.example.zipfit.service.NoticeRuleReviewService;
import com.example.zipfit.service.ShNoticeUploadService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminShNoticeUploadTest {

    @Test
    void PDF와_제목과_원문_주소로_공고를_등록한다() throws Exception {
        var service = mock(ShNoticeUploadService.class);
        var controller = new AdminController(service, mock(NoticeFileRepository.class),
                mock(NoticeRepository.class), mock(NoticeExtractRepository.class), mock(NoticeRuleReviewService.class),
                mock(NoticePdfService.class));
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();
        var file = new MockMultipartFile("file", "notice.pdf", "application/pdf",
                "%PDF-1.7".getBytes(StandardCharsets.US_ASCII));
        String title = "SH 공고 등록 테스트";
        String detailUrl = "https://www.i-sh.co.kr/main/view.do?seq=310650";
        when(service.upload(file, title, detailUrl)).thenReturn(42L);

        mvc.perform(multipart("/admin/notices/upload")
                        .file(file)
                        .param("title", title)
                        .param("detailUrl", detailUrl))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("NOTICE_UPLOADED"))
                .andExpect(jsonPath("$.data.noticeId").value(42));

        verify(service).upload(file, title, detailUrl);
    }
}
