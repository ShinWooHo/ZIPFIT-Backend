package com.example.zipfit.service;

import com.example.zipfit.client.LhApiClient;
import com.example.zipfit.repository.NoticeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Optional;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

import com.example.zipfit.dto.lh.LhNoticeItem;
import com.example.zipfit.domain.Notice;
import com.example.zipfit.dto.lh.LhScheduleItem;
import com.example.zipfit.dto.lh.LhFileItem;
import com.example.zipfit.domain.NoticeFile;
import com.example.zipfit.repository.NoticeFileRepository;
import com.example.zipfit.dto.lh.LhSupplyItem;
import com.example.zipfit.domain.SupplyUnit;
import com.example.zipfit.repository.SupplyUnitRepository;

@Service
@RequiredArgsConstructor
public class NoticeCollectService {

    private static final DateTimeFormatter DOT_DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd");
    private static final String CORRECTION_PREFIX = "[정정공고]";   // 정정공고 제목 앞에 붙는 표시
    private static final String CLOSED_STATUS = "접수마감";         // LH 목록의 공고 상태 값

    private final LhApiClient lhApiClient;
    private final NoticeRepository noticeRepository;
    private final NoticeFileRepository noticeFileRepository;
    private final SupplyUnitRepository supplyUnitRepository;

    private LocalDateTime toDateTime(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        return LocalDate.parse(text, DOT_DATE).atStartOfDay();
    }

    // 글자를 숫자로 바꿈. 비었거나 숫자가 아니면 null (모름으로 둠)
    private Integer toInt(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return null;
        }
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
        return collect(startDate, endDate, uppAisTpCd, null);
    }

    // status가 있으면 그 공고 상태(공고중, 접수중, 정정공고중)인 공고만 받음. null이면 전부
    @Transactional
    public int collect(String startDate, String endDate, String uppAisTpCd, String status) {
        String body = fetchList(startDate, endDate, uppAisTpCd, status, 1);
        List<LhNoticeItem> items = lhApiClient.parseNoticeList(body);

        int allCount = 0;
        if (!items.isEmpty()) {
            allCount = Integer.parseInt(items.get(0).allCount());
        }

        int totalPages = (allCount + 9) / 10;

        System.out.println("=====전체 " + allCount + "개, " + totalPages + "페이지=====");

        int saved = 0;
        for (int page = 1; page <= totalPages; page++) {
            if (page > 1) {
                body = fetchList(startDate, endDate, uppAisTpCd, status, page);
                items = lhApiClient.parseNoticeList(body);
            }
            for (LhNoticeItem item : items) {
                saveOrUpdate(item);
                saved++;
            }
            System.out.println("=====" + page + "페이지 저장 완료=====");
        }
        return saved;
    }

    private String fetchList(String startDate, String endDate, String uppAisTpCd, String status, int page) {
        return status == null
                ? lhApiClient.fetchNoticeList(startDate, endDate, uppAisTpCd, page)
                : lhApiClient.fetchNoticeList(startDate, endDate, uppAisTpCd, status, page);
    }

    // 공고 마감일이 지났는데 아직 접수마감이 아닌 LH 공고를 접수마감으로 바꿈
    // 접수 중인 공고만 받아 오면 마감된 공고는 목록에 안 나와서 상태가 옛날 값으로 남기 때문.
    // 마감일이 연장된 공고는 다음 수집 때 목록에 다시 나와 원래 상태로 돌아옴
    @Transactional
    public int closeExpired(LocalDateTime now) {
        List<Notice> expired = noticeRepository.findLhOpenClosedBefore(now.toLocalDate().atStartOfDay());
        for (Notice notice : expired) {
            notice.updateFromList(notice.getTitle(), notice.getCloseDate(), CLOSED_STATUS);
        }
        return expired.size();
    }

    /** 정정공고를 원공고와 연결
     * lh목록이 최신순이라 정정공고가 원공고보다 먼저 저장댐 그래서 바로 연결하는게 아니라 수집 후 따로 돌려서 연결
     * 제목 앞에 [정정공고]를 뺀 형식으로 찾음. 대신 이런 방식은 정정공고를 두번 낼 시 이전 정정공고로 연결됨.
     */

    @Transactional
    public int linkCorrections(){
        List<Notice> corrections = noticeRepository.findByTitleStartingWith(CORRECTION_PREFIX);

        int linked = 0;
        for(Notice correction : corrections){
            String originalTitle = correction.getTitle().substring(CORRECTION_PREFIX.length()).trim();
            Long originalId = noticeRepository.findFirstByTitleOrderByPostDateDesc(originalTitle)
                    .map(Notice::getId).orElse(null);
            correction.markCorrection(originalId);
            if(originalId != null){
                linked++;
            }
        }
        System.out.println("===== 정정공고 " + corrections.size() + "건 중 " + linked + "건 원공고 연결 =====");
        return linked;
    }

    // 공고 하나의 공급정보(단지·주택형·세대수)를 저장
    @Transactional
    public void collectSupply(Long noticeId) {
        Notice notice = noticeRepository.findById(noticeId).orElseThrow();

        List<SupplyUnit> existingUnits = supplyUnitRepository.findByNoticeIdOrderByIdAsc(noticeId);
        boolean needsLocationBackfill = existingUnits.stream()
                .anyMatch(unit -> unit.getLocation() == null || unit.getLocation().isBlank());
        if (!existingUnits.isEmpty() && !needsLocationBackfill) {
            return;
        }

        String body = lhApiClient.fetchSupplyInfo(
                notice.getPanId(), notice.getSplInfTpCd(), notice.getCcrCnntSysDsCd(),
                notice.getUppAisTpCd(), notice.getAisTpCd());
        List<LhSupplyItem> items = lhApiClient.parseBlock(body, "dsList01", LhSupplyItem.class);

        if (existingUnits.isEmpty()) {
            for (LhSupplyItem item : items) {
                supplyUnitRepository.save(SupplyUnit.builder()
                        .notice(notice)
                        .complexName(item.complexName())
                        .houseType(item.houseType())
                        .supplyCount(toInt(item.supplyCount()))
                        .location(item.location())
                        .build());
            }
        } else {
            List<SupplyUnit> unmatchedUnits = new ArrayList<>(existingUnits);
            for (LhSupplyItem item : items) {
                if (item.location() == null || item.location().isBlank()) {
                    continue;
                }
                SupplyUnit unit = unmatchedUnits.stream()
                        .filter(existing -> Objects.equals(existing.getComplexName(), item.complexName())
                                && Objects.equals(existing.getHouseType(), item.houseType())
                                && (existing.getLocation() == null || existing.getLocation().isBlank()))
                        .findFirst()
                        .orElse(null);
                if (unit != null) {
                    unit.updateLocation(item.location());
                    unmatchedUnits.remove(unit);
                }
            }
        }
        System.out.println("===== 공급정보 저장: " + items.size() + "줄 =====");
    }

    // 공고 하나의 상세 API를 불러 접수 시작·마감일을 채움
    @Transactional
    public void collectDetail(Long noticeId) {
        Notice notice = noticeRepository.findById(noticeId).orElseThrow();   // DB에서 공고 꺼내기 (없으면 에러)

        String body = lhApiClient.fetchNoticeDetail(
                notice.getPanId(), notice.getSplInfTpCd(), notice.getCcrCnntSysDsCd(),
                notice.getUppAisTpCd(), notice.getAisTpCd());
        List<LhScheduleItem> schedules = lhApiClient.parseBlock(body, "dsSplScdl", LhScheduleItem.class);

        LocalDateTime start = null;   // 가장 이른 접수 시작일
        LocalDateTime end = null;     // 가장 늦은 접수 마감일
        for (LhScheduleItem s : schedules) {
            LocalDateTime st = toDateTime(s.applyStart());
            LocalDateTime ed = toDateTime(s.applyEnd());
            if (st != null && (start == null || st.isBefore(start))) start = st;   // 더 이르면 교체
            if (ed != null && (end == null || ed.isAfter(end))) end = ed;           // 더 늦으면 교체
        }

        notice.updateFromDetail(start, end);   // 값만 바꾸면 끝나는 시점에 자동 UPDATE

        List<LhFileItem> files = lhApiClient.parseBlock(body, "dsAhflInfo", LhFileItem.class);
        int newFiles = 0;   // 이번에 새로 저장한 파일 수
        for (LhFileItem f : files) {
            // 주소가 없거나 이미 저장된 파일이면 건너뜀
            if (f.url() == null || noticeFileRepository.existsByNoticeAndFileUrl(notice, f.url())) {
                continue;
            }
            noticeFileRepository.save(NoticeFile.builder()
                    .notice(notice)
                    .fileRole(f.fileRole())
                    .fileName(f.fileName())
                    .fileUrl(f.url())
                    .build());
            newFiles++;
        }
        System.out.println("===== 상세 저장: " + start + " ~ " + end + ", 새 첨부 " + newFiles + "개 =====");
    }
}