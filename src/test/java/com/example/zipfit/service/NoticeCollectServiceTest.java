package com.example.zipfit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.example.zipfit.client.LhApiClient;
import com.example.zipfit.domain.Notice;
import com.example.zipfit.domain.SupplyUnit;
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
}