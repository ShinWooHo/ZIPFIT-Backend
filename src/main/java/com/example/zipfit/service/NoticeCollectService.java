package com.example.zipfit.service;

import com.example.zipfit.client.LhApiClient;
import com.example.zipfit.repository.NoticeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;

import com.example.zipfit.dto.lh.LhNoticeItem;
import com.example.zipfit.domain.Notice;
import com.example.zipfit.dto.lh.LhScheduleItem;
import com.example.zipfit.dto.lh.LhComplexItem;
import com.example.zipfit.dto.lh.LhFileItem;
import com.example.zipfit.domain.NoticeFile;
import com.example.zipfit.repository.NoticeFileRepository;
import com.example.zipfit.dto.lh.LhSupplyItem;
import com.example.zipfit.domain.SupplyUnit;
import com.example.zipfit.repository.SupplyUnitRepository;

@Slf4j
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

    // 접수 일정의 날짜. 유형에 따라 "2026.12.01"이나 "2026-12-31 18:00"으로 와서 날짜 부분만 읽음
    // 모양이 다르면 null (공고 한 건의 접수일을 못 읽었다고 상세 수집 전체를 실패시키지 않음)
    static LocalDateTime toScheduleDate(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String day = text.strip();
        if (day.length() > 10) {
            day = day.substring(0, 10); // 뒤에 붙은 시각은 버림
        }
        try {
            return LocalDate.parse(day.replace('-', '.'), DOT_DATE).atStartOfDay();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    // 둘 중 값이 있는 쪽. 둘 다 비었으면 null
    private static String firstNonBlank(String first, String second) {
        return first != null && !first.isBlank() ? first : second != null && !second.isBlank() ? second : null;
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

        log.info("목록 수집 {} {}: 전체 {}개, {}페이지", uppAisTpCd, status, allCount, totalPages);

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
        noticeRepository.refreshShApplicationStatuses(now);
        return expired.size();
    }

    /** 정정공고를 바로 앞 판과 연결
     * lh목록이 최신순이라 정정공고가 원공고보다 먼저 저장댐 그래서 바로 연결하는게 아니라 수집 후 따로 돌려서 연결
     * 제목 앞의 [정정공고]를 전부 뗀 제목이 같은 공고를 한 묶음(원공고 + 정정공고들)으로 봄
     * 묶음을 게시일순으로 세우고 정정공고마다 바로 앞 판의 번호를 넣음. 예: 원공고 <- 1차 정정 <- 2차 정정
     * 목록·다운로드·추출은 "다른 공고가 가리키는 공고"를 숨기므로, 이렇게 이어 두면 가장 최신 판만 남음
     * (전에는 [정정공고]를 한 번만 떼고 원공고에만 연결해서, 정정이 두 번 나오거나 접두사가 두 번 붙으면 옛 판이 그대로 보였음)
     */
    @Transactional
    public int linkCorrections(){
        List<Notice> corrections = noticeRepository.findByTitleStartingWith(CORRECTION_PREFIX);

        // 접두사를 뗀 제목 -> 그 제목의 정정공고들
        Map<String, List<Notice>> groups = new LinkedHashMap<>();
        for(Notice correction : corrections){
            groups.computeIfAbsent(baseTitle(correction.getTitle()), key -> new ArrayList<>()).add(correction);
        }

        int linked = 0;
        for(Map.Entry<String, List<Notice>> group : groups.entrySet()){
            List<Notice> versions = new ArrayList<>(group.getValue());
            // 원공고는 제목이 똑같은 공고 중 가장 최근 것 하나만 (같은 제목으로 다시 올라온 예전 공고와 섞이지 않게)
            noticeRepository.findFirstByTitleOrderByPostDateDesc(group.getKey()).ifPresent(versions::add);
            versions.sort(VERSION_ORDER);

            for(int i = 0; i < versions.size(); i++){
                Notice version = versions.get(i);
                if(correctionCount(version.getTitle()) == 0){
                    continue; // 원공고는 정정공고로 표시하지 않음
                }
                Long previousId = i == 0 ? null : versions.get(i - 1).getId();
                version.markCorrection(previousId);
                if(previousId != null){
                    linked++;
                }
            }
        }
        log.info("정정공고 {}건 중 {}건 앞 판과 연결", corrections.size(), linked);
        return linked;
    }

    // 같은 공고의 여러 판을 오래된 것부터: 게시일 -> [정정공고]가 붙은 횟수(원공고가 먼저) -> 공고 식별번호
    private static final Comparator<Notice> VERSION_ORDER = Comparator
            .comparing(Notice::getPostDate, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(notice -> correctionCount(notice.getTitle()))
            .thenComparing(Notice::getPanId, Comparator.nullsFirst(Comparator.naturalOrder()));

    // 제목 앞에 [정정공고]가 몇 번 붙었는지
    static int correctionCount(String title){
        int count = 0;
        String rest = title == null ? "" : title.strip();
        while(rest.startsWith(CORRECTION_PREFIX)){
            rest = rest.substring(CORRECTION_PREFIX.length()).strip();
            count++;
        }
        return count;
    }

    // 제목 앞의 [정정공고]를 전부 뗀 제목. "[정정공고][정정공고] 제목"도 "제목"이 됨
    static String baseTitle(String title){
        String rest = title == null ? "" : title.strip();
        while(rest.startsWith(CORRECTION_PREFIX)){
            rest = rest.substring(CORRECTION_PREFIX.length()).strip();
        }
        return rest;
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
                        .supplyCount(toInt(firstNonBlank(item.supplyCount(), item.totalCount())))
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
        log.info("공급정보 저장: 공고 {} {}줄", noticeId, items.size());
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
            LocalDateTime st = toScheduleDate(firstNonBlank(s.applyStart(), s.applyStartTime()));
            LocalDateTime ed = toScheduleDate(firstNonBlank(s.applyEnd(), s.applyEndTime()));
            if (st != null && (start == null || st.isBefore(start))) start = st;   // 더 이르면 교체
            if (ed != null && (end == null || ed.isAfter(end))) end = ed;           // 더 늦으면 교체
        }

        // 이번 응답에서 못 읽은 날짜는 이미 있던 값을 그대로 둠 (응답이 비었을 때 접수일이 지워지지 않게)
        notice.updateFromDetail(start != null ? start : notice.getApplyStartDate(),
                end != null ? end : notice.getApplyEndDate());   // 값만 바꾸면 끝나는 시점에 자동 UPDATE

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
        // 일정도 첨부도 없는 응답은 정상 응답이 아닐 수 있어 소재지를 "찾아봤음"으로 남기지 않음 (다음에 다시 시도)
        boolean looksValid = !schedules.isEmpty() || !files.isEmpty();
        int located = looksValid
                ? fillLocations(noticeId, lhApiClient.parseBlock(body, "dsSbd", LhComplexItem.class)) : 0;
        log.info("상세 저장: 공고 {} 접수 {} ~ {}, 새 첨부 {}개, 소재지 {}줄", noticeId, start, end, newFiles, located);
    }

    private static final int LOCATION_LENGTH = 200; // supply_unit.location 칸 길이

    // 공급정보의 빈 소재지를 상세 응답의 단지 주소(dsSbd)로 채움. 단지명이 같은 줄에 넣음
    // 공급정보 API에는 주소가 없어서 상세를 받을 때 채워야 함
    // 주소를 못 찾은 줄은 빈 글자로 남김: null은 "아직 안 찾아봄"이라 상세 수집 대상에 다시 잡히기 때문
    private int fillLocations(Long noticeId, List<LhComplexItem> complexes) {
        Map<String, String> addresses = new LinkedHashMap<>(); // 단지명 -> 주소
        for (LhComplexItem complex : complexes) {
            String address = firstNonBlank(complex.address(), null);
            if (complex.complexName() == null || address == null) {
                continue;
            }
            String detail = firstNonBlank(complex.detail(), null);
            String full = detail == null ? address.strip() : address.strip() + " " + detail.strip();
            if (full.length() > LOCATION_LENGTH) {
                full = full.substring(0, LOCATION_LENGTH); // 칸 길이를 넘으면 저장이 실패해 상세 전체가 취소됨
            }
            addresses.putIfAbsent(complex.complexName().strip(), full);
        }
        int filled = 0;
        for (SupplyUnit unit : supplyUnitRepository.findByNoticeIdOrderByIdAsc(noticeId)) {
            if (unit.getLocation() != null) {
                continue; // 이미 채웠거나 찾아봤던 줄
            }
            String address = unit.getComplexName() == null ? null : addresses.get(unit.getComplexName().strip());
            unit.updateLocation(address == null ? "" : address); // 값만 바꾸면 끝날 때 자동 UPDATE
            if (address != null) {
                filled++;
            }
        }
        return filled;
    }
}
