package com.example.zipfit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.example.zipfit.client.LhApiClient;
import com.example.zipfit.domain.Notice;
import com.example.zipfit.domain.SupplyUnit;
import com.example.zipfit.dto.lh.LhComplexItem;
import com.example.zipfit.dto.lh.LhFileItem;
import com.example.zipfit.dto.lh.LhScheduleItem;
import com.example.zipfit.dto.lh.LhSupplyItem;
import com.example.zipfit.repository.NoticeFileRepository;
import com.example.zipfit.repository.NoticeRepository;
import com.example.zipfit.repository.SupplyUnitRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class NoticeCollectServiceTest {

    @Test
    void 기존_공급정보의_누락된_소재지를_재수집해_갱신한다() {
        LhApiClient lhApiClient = mock(LhApiClient.class);
        NoticeRepository noticeRepository = mock(NoticeRepository.class);
        SupplyUnitRepository supplyUnitRepository = mock(SupplyUnitRepository.class);
        Notice notice = Notice.builder().build();
        SupplyUnit existingUnit = SupplyUnit.builder()
                .notice(notice)
                .complexName("수원 단지")
                .houseType("59A")
                .supplyCount(2)
                .build();

        when(noticeRepository.findById(1L)).thenReturn(Optional.of(notice));
        when(supplyUnitRepository.findByNoticeIdOrderByIdAsc(1L)).thenReturn(List.of(existingUnit));
        when(lhApiClient.fetchSupplyInfo(null, null, null, null, null)).thenReturn("response");
        when(lhApiClient.<LhSupplyItem>parseBlock("response", "dsList01", LhSupplyItem.class))
                .thenReturn(List.of(new LhSupplyItem("수원 단지", "59A", "2", "경기도 수원시 팔달구")));

        new NoticeCollectService(lhApiClient, noticeRepository, mock(NoticeFileRepository.class), supplyUnitRepository)
                .collectSupply(1L);

        assertEquals("경기도 수원시 팔달구", existingUnit.getLocation());
        verify(supplyUnitRepository, never()).save(existingUnit);
    }

    @Test
    void 접수_일정은_점_날짜와_시각이_붙은_날짜를_모두_읽는다() {
        assertEquals(java.time.LocalDateTime.of(2026, 12, 1, 0, 0), NoticeCollectService.toScheduleDate("2026.12.01"));
        assertEquals(java.time.LocalDateTime.of(2026, 12, 31, 0, 0),
                NoticeCollectService.toScheduleDate("2026-12-31 18:00")); // 전세임대 모양
        assertEquals(null, NoticeCollectService.toScheduleDate(""));
        assertEquals(null, NoticeCollectService.toScheduleDate("~")); // 날짜가 아닌 글자는 모름으로
    }

    @Test
    void 상세를_받으면_전세임대_접수_기간과_단지_주소를_채운다() {
        LhApiClient lhApiClient = mock(LhApiClient.class);
        NoticeRepository noticeRepository = mock(NoticeRepository.class);
        SupplyUnitRepository supplyUnitRepository = mock(SupplyUnitRepository.class);
        Notice notice = Notice.builder().build();
        SupplyUnit matched = SupplyUnit.builder().notice(notice).complexName("서울가좌역 행복주택").houseType("16형").build();
        SupplyUnit unmatched = SupplyUnit.builder().notice(notice).complexName("없는 단지").houseType("26형").build();
        SupplyUnit already = SupplyUnit.builder().notice(notice).complexName("서울가좌역 행복주택").houseType("36형")
                .location("이미 있던 주소").build();

        when(noticeRepository.findById(1L)).thenReturn(Optional.of(notice));
        when(lhApiClient.fetchNoticeDetail(null, null, null, null, null)).thenReturn("response");
        when(lhApiClient.<LhScheduleItem>parseBlock("response", "dsSplScdl", LhScheduleItem.class))
                .thenReturn(List.of(new LhScheduleItem(null, null, null, "2026-03-24 10:00", "2026-12-31 18:00")));
        when(lhApiClient.<LhFileItem>parseBlock("response", "dsAhflInfo", LhFileItem.class)).thenReturn(List.of());
        when(lhApiClient.<LhComplexItem>parseBlock("response", "dsSbd", LhComplexItem.class))
                .thenReturn(List.of(new LhComplexItem("서울가좌역 행복주택", "서울특별시 마포구 성암로 28", "일원"),
                        new LhComplexItem(null, null, null))); // 가정어린이집처럼 빈 줄이 오는 경우
        when(supplyUnitRepository.findByNoticeIdOrderByIdAsc(1L)).thenReturn(List.of(matched, unmatched, already));

        new NoticeCollectService(lhApiClient, noticeRepository, mock(NoticeFileRepository.class), supplyUnitRepository)
                .collectDetail(1L);

        assertEquals(java.time.LocalDateTime.of(2026, 3, 24, 0, 0), notice.getApplyStartDate());
        assertEquals(java.time.LocalDateTime.of(2026, 12, 31, 0, 0), notice.getApplyEndDate());
        assertEquals("서울특별시 마포구 성암로 28 일원", matched.getLocation());
        assertEquals("", unmatched.getLocation()); // 못 찾은 줄은 빈 글자: 다음 수집 대상에 다시 잡히지 않음
        assertEquals("이미 있던 주소", already.getLocation());
    }

    @Test
    void 일정도_첨부도_없는_응답이면_접수일과_소재지를_건드리지_않는다() {
        LhApiClient lhApiClient = mock(LhApiClient.class);
        NoticeRepository noticeRepository = mock(NoticeRepository.class);
        SupplyUnitRepository supplyUnitRepository = mock(SupplyUnitRepository.class);
        Notice notice = Notice.builder().build();
        notice.updateFromDetail(java.time.LocalDateTime.of(2026, 12, 1, 0, 0), java.time.LocalDateTime.of(2026, 12, 2, 0, 0));
        SupplyUnit unit = SupplyUnit.builder().notice(notice).complexName("서울가좌역 행복주택").build();

        when(noticeRepository.findById(1L)).thenReturn(Optional.of(notice));
        when(lhApiClient.fetchNoticeDetail(null, null, null, null, null)).thenReturn("response"); // 블록이 하나도 없는 응답
        when(supplyUnitRepository.findByNoticeIdOrderByIdAsc(1L)).thenReturn(List.of(unit));

        new NoticeCollectService(lhApiClient, noticeRepository, mock(NoticeFileRepository.class), supplyUnitRepository)
                .collectDetail(1L);

        assertEquals(java.time.LocalDateTime.of(2026, 12, 1, 0, 0), notice.getApplyStartDate());
        assertEquals(java.time.LocalDateTime.of(2026, 12, 2, 0, 0), notice.getApplyEndDate());
        assertEquals(null, unit.getLocation()); // 빈 글자로 바꾸지 않아 다음에 다시 시도함
    }

    @Test
    void 전세임대_공급정보는_총공급물량을_호수로_저장한다() {
        LhApiClient lhApiClient = mock(LhApiClient.class);
        NoticeRepository noticeRepository = mock(NoticeRepository.class);
        SupplyUnitRepository supplyUnitRepository = mock(SupplyUnitRepository.class);
        Notice notice = Notice.builder().build();

        when(noticeRepository.findById(1L)).thenReturn(Optional.of(notice));
        when(supplyUnitRepository.findByNoticeIdOrderByIdAsc(1L)).thenReturn(List.of());
        when(lhApiClient.fetchSupplyInfo(null, null, null, null, null)).thenReturn("response");
        when(lhApiClient.<LhSupplyItem>parseBlock("response", "dsList01", LhSupplyItem.class))
                .thenReturn(List.of(new LhSupplyItem("전세(서울종로구)", null, null, null, "30")));

        new NoticeCollectService(lhApiClient, noticeRepository, mock(NoticeFileRepository.class), supplyUnitRepository)
                .collectSupply(1L);

        var saved = org.mockito.ArgumentCaptor.forClass(SupplyUnit.class);
        verify(supplyUnitRepository).save(saved.capture());
        assertEquals(30, saved.getValue().getSupplyCount());
    }

    private static final String PREFIX = "[정정공고]";

    private static Notice notice(long id, String title, String postDate, String panId) {
        Notice notice = Notice.builder().title(title).panId(panId)
                .postDate(java.time.LocalDate.parse(postDate).atStartOfDay()).build();
        org.springframework.test.util.ReflectionTestUtils.setField(notice, "id", id);
        return notice;
    }

    private static int link(NoticeRepository noticeRepository) {
        return new NoticeCollectService(mock(LhApiClient.class), noticeRepository,
                mock(NoticeFileRepository.class), mock(SupplyUnitRepository.class)).linkCorrections();
    }

    @Test
    void 정정공고가_두_번_나오면_바로_앞_판을_차례로_가리킨다() {
        // 5626(원공고) <- 5624(1차 정정) <- 5565(2차 정정): 1차와 2차 정정은 제목이 똑같다
        Notice original = notice(5626, "수원당수 행복주택 입주자 모집", "2026-11-18", "2015122300021108");
        Notice first = notice(5624, PREFIX + "수원당수 행복주택 입주자 모집", "2026-11-19", "2015122300021119");
        Notice second = notice(5565, PREFIX + "수원당수 행복주택 입주자 모집", "2026-11-26", "2015122300021149");
        NoticeRepository noticeRepository = mock(NoticeRepository.class);
        when(noticeRepository.findByTitleStartingWith(PREFIX)).thenReturn(List.of(second, first));
        when(noticeRepository.findFirstByTitleOrderByPostDateDesc("수원당수 행복주택 입주자 모집"))
                .thenReturn(Optional.of(original));

        assertEquals(2, link(noticeRepository));

        // 1차 정정도 2차 정정이 가리키게 되어, 목록에는 2차 정정만 남는다
        assertEquals(5626L, first.getOriginalNoticeId());
        assertEquals(5624L, second.getOriginalNoticeId());
        assertEquals(null, original.getOriginalNoticeId());
        assertEquals(null, original.getIsCorrection()); // 원공고는 정정공고로 표시하지 않음
    }

    @Test
    void 접두사가_두_번_붙은_정정공고도_원공고와_연결한다() {
        // 5631(원공고) <- 5568("[정정공고][정정공고]제목")
        Notice original = notice(5631, "대전광역시 유성구 국민임대 예비입주자모집공고", "2026-11-16", "2015122300021036");
        Notice correction = notice(5568, PREFIX + PREFIX + " 대전광역시 유성구 국민임대 예비입주자모집공고",
                "2026-11-25", "2015122300021135");
        NoticeRepository noticeRepository = mock(NoticeRepository.class);
        when(noticeRepository.findByTitleStartingWith(PREFIX)).thenReturn(List.of(correction));
        when(noticeRepository.findFirstByTitleOrderByPostDateDesc("대전광역시 유성구 국민임대 예비입주자모집공고"))
                .thenReturn(Optional.of(original));

        assertEquals(1, link(noticeRepository));
        assertEquals(5631L, correction.getOriginalNoticeId());
    }

    @Test
    void 게시일이_같으면_원공고를_앞_판으로_본다() {
        // 5627(원공고)과 5628(정정공고)이 같은 날 게시됨
        Notice original = notice(5627, "양산시 국민임대주택 예비입주자 완화 모집", "2026-11-16", "2015122300021069");
        Notice correction = notice(5628, PREFIX + "양산시 국민임대주택 예비입주자 완화 모집", "2026-11-16", "2015122300021094");
        NoticeRepository noticeRepository = mock(NoticeRepository.class);
        when(noticeRepository.findByTitleStartingWith(PREFIX)).thenReturn(List.of(correction));
        when(noticeRepository.findFirstByTitleOrderByPostDateDesc("양산시 국민임대주택 예비입주자 완화 모집"))
                .thenReturn(Optional.of(original));

        assertEquals(1, link(noticeRepository));
        assertEquals(5627L, correction.getOriginalNoticeId());
    }

    @Test
    void 원공고를_못_찾은_정정공고는_번호_없이_정정공고로만_표시한다() {
        Notice correction = notice(7, PREFIX + "원공고가 수집되지 않은 공고", "2026-11-20", "2015122300021200");
        NoticeRepository noticeRepository = mock(NoticeRepository.class);
        when(noticeRepository.findByTitleStartingWith(PREFIX)).thenReturn(List.of(correction));
        when(noticeRepository.findFirstByTitleOrderByPostDateDesc("원공고가 수집되지 않은 공고")).thenReturn(Optional.empty());

        assertEquals(0, link(noticeRepository));
        assertEquals(Boolean.TRUE, correction.getIsCorrection());
        assertEquals(null, correction.getOriginalNoticeId());
    }
}