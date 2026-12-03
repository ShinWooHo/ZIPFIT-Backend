package com.example.zipfit.controller;

import com.example.zipfit.dto.notice.NoticeRankRequestDto;
import com.example.zipfit.dto.notice.NoticeRankResponseDto;
import com.example.zipfit.error.GlobalExceptionHandler;
import com.example.zipfit.service.NoticeRankJob;
import com.example.zipfit.service.NoticeRankService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NoticeRankControllerTest { // 선정 순위 조회와 추출 실행의 주소·응답 모양 확인

    private final NoticeRankService rankService = mock(NoticeRankService.class);
    private final NoticeRankJob rankJob = mock(NoticeRankJob.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new NoticeRankController(rankService, rankJob))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void 순위_기준과_단지별_내_순위를_내려준다() throws Exception {
        var criterion = new NoticeRankResponseDto.Criterion(null, null, null, new BigDecimal("50"), 1, "RESIDENCE",
                "경기도 이천시", null, "이천시 거주", "1순위 : 이천시에 거주하는 자", 3);
        var unit = new NoticeRankResponseDto.UnitRank("이천갈산3", null, "46", new BigDecimal("46"), 10,
                "경기도 이천시 영창로 315", "RANKED", 1, List.of(), null);
        when(rankService.getRanks(eq(5574L), any()))
                .thenReturn(new NoticeRankResponseDto(5574L, "RANKED", "순위에 따라 뽑는 공고", null, null, List.of(criterion), List.of(unit)));

        mvc.perform(post("/notices/5574/ranks").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"residence\":\"경기도 이천시 갈산동\",\"subscriptionCount\":24}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("NOTICE_RANKS_FETCHED"))
                .andExpect(jsonPath("$.data.selection").value("RANKED"))
                .andExpect(jsonPath("$.data.criteria[0].regions").value("경기도 이천시"))
                .andExpect(jsonPath("$.data.units[0].rankNo").value(1));

        verify(rankService).getRanks(5574L, new NoticeRankRequestDto("경기도 이천시 갈산동", 24));
    }

    @Test
    void 본문_없이_보내도_순위_기준은_조회한다() throws Exception {
        when(rankService.getRanks(5574L, null))
                .thenReturn(new NoticeRankResponseDto(5574L, "NOT_EXTRACTED", "아직 확인하지 않음", null, null, List.of(), List.of()));

        mvc.perform(post("/notices/5574/ranks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.selection").value("NOT_EXTRACTED"));
    }

    @Test
    void 납입_횟수가_음수면_400이다() throws Exception {
        mvc.perform(post("/notices/5574/ranks").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subscriptionCount\":-1}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(rankService);
    }

    @Test
    void 추출은_처리_건수와_토큰_사용량을_내려준다() throws Exception {
        when(rankJob.runPending(2)).thenReturn(new NoticeRankJob.Summary(2, 1, 1, 0, 200000, 900));

        mvc.perform(post("/admin/notices/ranks/extract").param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("NOTICE_RANKS_EXTRACTED"))
                .andExpect(jsonPath("$.data.passed").value(1))
                .andExpect(jsonPath("$.data.inputTokens").value(200000));
    }
}
