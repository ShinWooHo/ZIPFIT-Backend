package com.example.zipfit.controller;

import com.example.zipfit.constant.NoticeExtractStatus;
import com.example.zipfit.dto.notice.NoticeRuleResponseDto;
import com.example.zipfit.dto.notice.NoticeRulesResponseDto;
import com.example.zipfit.dto.notice.RegionCountResponseDto;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.GlobalExceptionHandler;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.service.ExtraQuestionService;
import com.example.zipfit.service.NoticeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NoticeRuleControllerTest { // #9 자격 조건, #10 지역별 공고 수의 주소와 응답 모양 확인

    private final NoticeService noticeService = mock(NoticeService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new NoticeController(mock(ExtraQuestionService.class), noticeService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void 자격_조건을_원문_근거와_쪽수까지_내려준다() throws Exception {
        var income = new NoticeRuleResponseDto(560L, "청년", 1, "MONTHLY_INCOME_MAX", "본인 월소득 상한",
                1, 0, "VALUE", new BigDecimal("3432027.00"), "원", "90%",
                "도시근로자 가구원수별 가구당 월평균소득", null, "1인 가구 20%p 가산", 7, true);
        when(noticeService.getNoticeRules(3604L))
                .thenReturn(new NoticeRulesResponseDto(3604L, NoticeExtractStatus.APPROVED, List.of(income)));

        mvc.perform(get("/notices/{noticeId}/rules", 3604))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("NOTICE_RULES_FETCHED"))
                .andExpect(jsonPath("$.data.noticeId").value(3604))
                .andExpect(jsonPath("$.data.extractStatus").value("APPROVED"))
                .andExpect(jsonPath("$.data.rules.length()").value(1))
                .andExpect(jsonPath("$.data.rules[0].fieldCode").value("MONTHLY_INCOME_MAX"))
                .andExpect(jsonPath("$.data.rules[0].label").value("본인 월소득 상한"))
                .andExpect(jsonPath("$.data.rules[0].valueNum").value(3432027.00))
                .andExpect(jsonPath("$.data.rules[0].unit").value("원"))
                .andExpect(jsonPath("$.data.rules[0].quote").value("1인 가구 20%p 가산"))
                .andExpect(jsonPath("$.data.rules[0].quotePage").value(7))
                .andExpect(jsonPath("$.data.rules[0].verified").value(true));
    }

    @Test
    void 아직_추출_전인_공고는_빈_목록과_상태를_내려준다() throws Exception {
        when(noticeService.getNoticeRules(10L))
                .thenReturn(new NoticeRulesResponseDto(10L, NoticeExtractStatus.PENDING, List.of()));

        mvc.perform(get("/notices/{noticeId}/rules", 10))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.extractStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.rules").isEmpty());
    }

    @Test
    void 없는_공고의_자격_조건은_404() throws Exception {
        when(noticeService.getNoticeRules(999L)).thenThrow(new BusinessException(ErrorCode.NOTICE_NOT_FOUND));

        mvc.perform(get("/notices/{noticeId}/rules", 999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOTICE_NOT_FOUND"));
    }

    @Test
    void 공고_번호가_숫자가_아니면_400() throws Exception {
        mvc.perform(get("/notices/{noticeId}/rules", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        verifyNoInteractions(noticeService);
    }

    @Test
    void 지역별_공고_수를_내려준다() throws Exception {
        when(noticeService.getRegionCounts(null)).thenReturn(List.of(
                new RegionCountResponseDto("경기도", 31L, 1544L),
                new RegionCountResponseDto("서울특별시", 4L, 167L)));

        // /notices/{noticeId}(상세)가 아니라 region-counts 주소로 들어가야 한다
        mvc.perform(get("/notices/region-counts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("NOTICE_REGION_COUNTS_FETCHED"))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].region").value("경기도"))
                .andExpect(jsonPath("$.data[0].openCount").value(31))
                .andExpect(jsonPath("$.data[0].totalCount").value(1544));
    }

    @Test
    void 지역별_공고_수에_공급_유형을_넘긴다() throws Exception {
        when(noticeService.getRegionCounts("행복주택")).thenReturn(List.of());

        mvc.perform(get("/notices/region-counts").param("supplyType", "행복주택"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
        verify(noticeService).getRegionCounts("행복주택");
    }
}
