package com.example.zipfit.service;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.zipfit.domain.NoticeFile;
import org.junit.jupiter.api.Test;

class NoticeExtractJobTest { // 한 공고에 pdf가 여러 개일 때 추출할 하나를 고르는 규칙

    private static NoticeFile file(long id, String role, String name) {
        NoticeFile file = mock(NoticeFile.class);
        when(file.getId()).thenReturn(id);
        when(file.getFileRole()).thenReturn(role);
        when(file.getFileName()).thenReturn(name);
        return file;
    }

    @Test
    void 요약본보다_전체_공고문을_고른다() {
        // 3633: 요약본이 나중에 올라와 있어 예전에는 요약본이 추출됐음
        NoticeFile full = file(18859, "공고문(PDF)", "장성군국민임대주택예비입주자모집공고문.pdf");
        NoticeFile summary = file(18860, "공고문(PDF)", "(요약)261116장성군국민임대주택예비입주자모집공고.pdf");

        assertSame(full, NoticeExtractJob.better(full, summary));
        assertSame(full, NoticeExtractJob.better(summary, full));
    }

    @Test
    void 공고문보다_정정공고문을_고른다() {
        NoticeFile original = file(20, "공고문(PDF)", "모집공고문.pdf");
        NoticeFile correction = file(10, "정정공고문(PDF)", "정정공고문.pdf"); // 번호가 앞서도 정정공고문이 우선

        assertSame(correction, NoticeExtractJob.better(original, correction));
        assertSame(correction, NoticeExtractJob.better(correction, original));
    }

    @Test
    void 종류가_같으면_나중에_올라온_것을_고른다() {
        NoticeFile first = file(18828, "공고문(PDF)", "영암용앙1국민임대예비입주자표준모집공고문.pdf");
        NoticeFile second = file(18830, "공고문(PDF)", "영암,해남지역_국민임대_예비입주자_모집공고문.pdf");

        assertSame(second, NoticeExtractJob.better(first, second));
        assertSame(second, NoticeExtractJob.better(second, first));
    }
}
