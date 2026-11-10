package com.example.zipfit.service.notice;

import com.example.zipfit.client.LhApiClient;
import com.example.zipfit.repository.notice.NoticeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;

import com.example.zipfit.dto.lh.LhNoticeItem;
import com.example.zipfit.entity.Notice;

@Service
@RequiredArgsConstructor
public class NoticeCollectService {

    private static final DateTimeFormatter DOT_DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd");

    private final LhApiClient lhApiClient;
    private final NoticeRepository noticeRepository;

    private LocalDateTime toDateTime(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        return LocalDate.parse(text, DOT_DATE).atStartOfDay();
    }

    private Notice toNotice(LhNoticeItem item) {
        return Notice.builder()
                .source("LH")
                .panId(item.panId())
                .uppAisTpCd(item.uppAisTpCd())
                .aisTpCd(item.aisTpCd())
                .splInfTpCd(item.splInfTpCd())
                .ccrCnntSysDsCd(item.ccrCnntSysDsCd())
                .supplyType(item.supplyType())
                .title(item.title())
                .region(item.region())
                .postDate(toDateTime(item.postDate()))
                .closeDate(toDateTime(item.closeDate()))
                .status(item.status())
                .detailUrl(item.detailUrl())
                .build();
    }

    private void saveOrUpdate(LhNoticeItem item) {
        if (item.panId() == null) {
            return;
        }

        Optional<Notice> found = noticeRepository.findByPanId(item.panId());

        if (found.isPresent()) {
            Notice notice = found.get();
            notice.updateFromList(item.title(), toDateTime(item.closeDate()), item.status());
        } else {
            noticeRepository.save(toNotice(item));
        }
    }

    @Transactional
    public int collect(String startDate, String endDate, String uppAisTpCd) {
        String body = lhApiClient.fetchNoticeList(startDate, endDate, uppAisTpCd);
        List<LhNoticeItem> items = lhApiClient.parseNoticeList(body);

        for (LhNoticeItem item : items) {
            saveOrUpdate(item);
        }
        return items.size();
    }
}