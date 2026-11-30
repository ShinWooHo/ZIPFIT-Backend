package com.example.zipfit.service;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ShNoticeExtractListenerTest {

    @Test
    void SH_등록_알림을_받으면_저장한_PDF로_AI_추출을_돌린다() {
        var runner = mock(NoticeExtractRunner.class);
        var listener = new ShNoticeExtractListener(runner);
        Path pdf = Path.of("data", "private", "notice-pdfs", "sh-notice-1.pdf");

        listener.extract(new ShNoticeUploadedEvent(42L, pdf));

        verify(runner).run(42L, pdf);
    }
}