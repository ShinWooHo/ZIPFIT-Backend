package com.example.zipfit.service;

import com.example.zipfit.client.LhApiClient;
import com.example.zipfit.repository.NoticeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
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
        System.out.println("===== 정정공고 " + corrections.size() + "건 중 " + linked + "건 앞 판과 연결 =====");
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