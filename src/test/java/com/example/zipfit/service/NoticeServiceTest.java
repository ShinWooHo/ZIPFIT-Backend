package com.example.zipfit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.zipfit.constant.NoticeExtractStatus;
import com.example.zipfit.domain.Notice;
import com.example.zipfit.dto.notice.NoticeRuleResponseDto;
import com.example.zipfit.dto.notice.RegionCountResponseDto;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.NoticeExtractRepository;
import com.example.zipfit.repository.NoticeFileRepository;
import com.example.zipfit.repository.NoticeRepository;
import com.example.zipfit.repository.SupplyUnitRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class NoticeServiceTest { // #9 자격 조건, #10 지역별 공고 수 조회

    private final NoticeRepository notices = mock(NoticeRepository.class);
    private final NoticeExtractRepository rules = mock(NoticeExtractRepository.class);
    private final NoticeService service = new NoticeService(
            notices, mock(SupplyUnitRepository.class), mock(NoticeFileRepository.class), rules);

    @Test
    void 자격_조건에_공고의_추출_상태를_붙여_돌려준다() {
        Notice notice = mock(Notice.class);
        when(notice.getId()).thenReturn(3604L);
        when(notice.getExtractStatus()).thenReturn(NoticeExtractStatus.APPROVED);
        when(notices.findById(3604L)).thenReturn(Optional.of(notice));
        var rule = new NoticeRuleResponseDto(551L, null, null, "TOTAL_ASSETS_HOUSEHOLD_MAX", "세대 총자산 상한",
                null, 0, "VALUE", new BigDecimal("345000000.00"), "원", "출산자녀 0명 기준 총자산 한도",
                null, null, "34,500", 8, true);
        when(rules.findRules(3604L)).thenReturn(List.of(rule));

        var result = service.getNoticeRules(3604L);

        assertEquals(3604L, result.noticeId());
        assertEquals(NoticeExtractStatus.APPROVED, result.extractStatus());
        assertEquals(List.of(rule), result.rules());
    }

    @Test
    void 없는_공고의_자격_조건은_공고_없음_오류() {
        when(notices.findById(999L)).thenReturn(Optional.empty());

        var error = assertThrows(BusinessException.class, () -> service.getNoticeRules(999L));

        assertEquals(ErrorCode.NOTICE_NOT_FOUND, error.getErrorCode());
        verifyNoInteractions(rules); // 없는 공고의 조건까지 조회하지 않음
    }

    @Test
    void 지역별_공고_수에서_빈_유형은_필터를_끈다() {
        var counts = List.of(new RegionCountResponseDto("경기도", 31L, 1544L));
        var today = java.time.LocalDate.now().atStartOfDay(); // 접수 중 수는 목록과 같이 오늘 0시 기준으로 센다
        when(notices.countByRegion(null, today)).thenReturn(counts);

        assertEquals(counts, service.getRegionCounts("  "));
        verify(notices).countByRegion(null, today);
    }

    private Notice noticeWithId(long id) {
        Notice notice = mock(Notice.class);
        when(notice.getId()).thenReturn(id);
        return notice;
    }

    @Test
    void 정정이_이어진_공고는_가장_최신_정정공고까지_따라간다() {
        // 5626(원공고) <- 5624(1차 정정) <- 5565(2차 정정)
        Notice first = noticeWithId(5624L);
        Notice second = noticeWithId(5565L);
        when(notices.findFirstByOriginalNoticeIdOrderByPostDateDesc(5626L)).thenReturn(Optional.of(first));
        when(notices.findFirstByOriginalNoticeIdOrderByPostDateDesc(5624L)).thenReturn(Optional.of(second));
        when(notices.findFirstByOriginalNoticeIdOrderByPostDateDesc(5565L)).thenReturn(Optional.empty());

        assertEquals(5565L, service.latestCorrectionId(5626L)); // 원공고에서도 최신 판으로 바로 안내
        assertEquals(5565L, service.latestCorrectionId(5624L));
        assertNull(service.latestCorrectionId(5565L)); // 최신 판은 안내할 정정공고가 없음
    }

    @Test
    void 숫자_값의_단위는_조건_코드로_정한다() {
        BigDecimal n = new BigDecimal("70");
        assertEquals("원", NoticeRuleResponseDto.unitOf("MONTHLY_INCOME_MAX", "VALUE", n));
        assertEquals("%", NoticeRuleResponseDto.unitOf("MONTHLY_INCOME_MAX", "NEEDS_REVIEW", n)); // 금액으로 못 만든 줄은 기준 %
        assertEquals("원", NoticeRuleResponseDto.unitOf("CAR_VALUE_HOUSEHOLD_MAX", "VALUE", n));
        assertEquals("원", NoticeRuleResponseDto.unitOf("TOTAL_ASSETS_SELF_MAX", "VALUE", n));
        assertEquals("세", NoticeRuleResponseDto.unitOf("AGE_MIN", "VALUE", n));
        assertEquals("개월", NoticeRuleResponseDto.unitOf("MARRIAGE_DURATION_MONTHS_MAX", "VALUE", n));
        assertNull(NoticeRuleResponseDto.unitOf("OTHER", "VALUE", n));
        assertNull(NoticeRuleResponseDto.unitOf("HOMELESS_SELF_EQ", "VALUE", null)); // 숫자가 없으면 단위도 없음
    }
}
