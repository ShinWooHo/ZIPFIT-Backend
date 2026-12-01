package com.example.zipfit.controller;

import com.example.zipfit.error.GlobalExceptionHandler;
import com.example.zipfit.repository.NoticeExtractRepository;
import com.example.zipfit.repository.NoticeFileRepository;
import com.example.zipfit.repository.NoticeRepository;
import com.example.zipfit.service.NoticePdfService;
import com.example.zipfit.service.NoticeRuleReviewService;
import com.example.zipfit.service.ShNoticeUploadService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminReviewHistoryTest {

    @Test
    void 공고_수정_이력을_관리자_및_변경_전후_값과_함께_조회한다() throws Exception {
        var notices = mock(NoticeRepository.class);
        var extractRepository = mock(NoticeExtractRepository.class);
        var controller = new AdminController(mock(ShNoticeUploadService.class), mock(NoticeFileRepository.class),
                notices, extractRepository,
                mock(NoticeRuleReviewService.class), mock(NoticePdfService.class));
        var mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        var history = List.of(new NoticeExtractRepository.ReviewHistory(3L, 108L, 42L, 7L, "관리자",
                "{\"valueNum\":3000000}", "{\"valueNum\":3200000}", "EDIT",
                LocalDateTime.parse("2026-12-01T10:00:00")));
        when(notices.existsById(108L)).thenReturn(true);
        when(extractRepository.findReviewHistory(108L)).thenReturn(history);

        mvc.perform(get("/admin/reviews/108/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("NOTICE_REVIEW_HISTORY_FETCHED"))
                .andExpect(jsonPath("$.data[0].reviewId").value(3))
                .andExpect(jsonPath("$.data[0].ruleId").value(42))
                .andExpect(jsonPath("$.data[0].adminName").value("관리자"))
                .andExpect(jsonPath("$.data[0].beforeValue").value("{\"valueNum\":3000000}"))
                .andExpect(jsonPath("$.data[0].afterValue").value("{\"valueNum\":3200000}"))
                .andExpect(jsonPath("$.data[0].resultStatus").value("EDIT"));

        verify(extractRepository).findReviewHistory(108L);
    }

    @Test
    void 존재하지_않는_공고의_수정_이력은_404를_반환한다() throws Exception {
        var notices = mock(NoticeRepository.class);
        var controller = new AdminController(mock(ShNoticeUploadService.class), mock(NoticeFileRepository.class),
                notices, mock(NoticeExtractRepository.class), mock(NoticeRuleReviewService.class),
                mock(NoticePdfService.class));
        var mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mvc.perform(get("/admin/reviews/108/history"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOTICE_NOT_FOUND"));
    }

    @Test
    void 모든_공고의_수정_이력을_공고_제목과_함께_조회한다() throws Exception {
        var extractRepository = mock(NoticeExtractRepository.class);
        var controller = new AdminController(mock(ShNoticeUploadService.class), mock(NoticeFileRepository.class),
                mock(NoticeRepository.class), extractRepository, mock(NoticeRuleReviewService.class),
                mock(NoticePdfService.class));
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();
        var history = List.of(new NoticeExtractRepository.AllReviewHistory(3L, 108L, "청년안심주택 입주자 모집",
                42L, 7L, "관리자", "{\"valueNum\":3000000}", "{\"valueNum\":3200000}", "EDIT",
                LocalDateTime.parse("2026-12-01T10:00:00")));
        when(extractRepository.findAllReviewHistory()).thenReturn(history);

        mvc.perform(get("/admin/review-logs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ADMIN_REVIEW_LOGS_FETCHED"))
                .andExpect(jsonPath("$.data[0].reviewId").value(3))
                .andExpect(jsonPath("$.data[0].noticeId").value(108))
                .andExpect(jsonPath("$.data[0].noticeTitle").value("청년안심주택 입주자 모집"))
                .andExpect(jsonPath("$.data[0].adminName").value("관리자"));

        verify(extractRepository).findAllReviewHistory();
    }
}