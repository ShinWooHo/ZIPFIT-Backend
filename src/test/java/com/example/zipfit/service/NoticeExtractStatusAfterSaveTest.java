package com.example.zipfit.service;

import org.junit.jupiter.api.Test;

import static com.example.zipfit.constant.NoticeExtractStatus.APPROVED;
import static com.example.zipfit.constant.NoticeExtractStatus.REVIEW_REQUIRED;
import static org.assertj.core.api.Assertions.assertThat;

class NoticeExtractStatusAfterSaveTest {

    @Test
    void LH는_검증을_통과하면_바로_공개한다() {
        assertThat(NoticeExtractService.statusAfterSave(true, false)).isEqualTo(APPROVED);
    }

    @Test
    void SH는_검증을_통과해도_관리자_검수를_거친다() {
        assertThat(NoticeExtractService.statusAfterSave(true, true)).isEqualTo(REVIEW_REQUIRED);
    }

    @Test
    void 검증에_실패하면_LH_SH_모두_검수_필요() {
        assertThat(NoticeExtractService.statusAfterSave(false, false)).isEqualTo(REVIEW_REQUIRED);
        assertThat(NoticeExtractService.statusAfterSave(false, true)).isEqualTo(REVIEW_REQUIRED);
    }
}