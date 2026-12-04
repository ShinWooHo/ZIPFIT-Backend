package com.example.zipfit.service;

import com.example.zipfit.domain.Notice;
import com.example.zipfit.constant.NoticeExtractStatus;
import com.example.zipfit.dto.notice.*;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.NoticeExtractRepository;
import com.example.zipfit.repository.NoticeFileRepository;
import com.example.zipfit.repository.NoticeRepository;
import com.example.zipfit.repository.SupplyUnitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * 공고 조회 API(#7~#10) 처리. 수집(NoticeCollectService)과 다른거임
 */
@Service
@RequiredArgsConstructor
public class NoticeService {
    // 한 번에 너무 많이 요청하지 못하게 막는 최대 개수
    private static final int MAX_PAGE_SIZE = 50;

    private final NoticeRepository noticeRepository;
    private final SupplyUnitRepository supplyUnitRepository;
    private final NoticeFileRepository noticeFileRepository;
    private final NoticeExtractRepository noticeExtractRepository;

    // 공고 목록을 최신 게시일 순으로 페이지 단위로 조회한다.
    @Transactional(readOnly = true)
    public NoticePageResponseDto getNoticeList(String supplyType, String region, boolean includeClosed, int page, int size) {
        // 음수 페이지나 너무 큰 size가 들어와도 안전한 범위로 맞춘다.
        int safePage = Math.max(page - 1, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        // 정렬(최신 게시일 순, 같으면 공고 번호 순)은 findNoticeList 쿼리 안에 있다. SH 공고는 게시일이 없어 쿼리에서 처리
        Pageable pageable = PageRequest.of(safePage, safeSize);

        var result = noticeRepository
                .findNoticeList(blankToNull(supplyType), blankToNull(region), includeClosed, LocalDate.now().atStartOfDay(), pageable)
                .map(FindAllNoticeResponseDto::from);
        return NoticePageResponseDto.from(result);
    }

    // 공고 하나의 상세(공급정보, 첨부, 정정공고 번호 포함)를 조회한다.
    @Transactional(readOnly = true)
    public NoticeDetailResponseDto getNoticeDetail(Long noticeId) {
        // 없는 번호면 404 에러로 끝냄
        Notice notice = findVisibleNotice(noticeId);

        List<SupplyUnitResponseDto> supplies = supplyUnitRepository
                .findByNoticeIdOrderByIdAsc(noticeId)
                .stream()
                .map(SupplyUnitResponseDto::from)
                .toList();

        List<NoticeFileResponseDto> files = noticeFileRepository
                .findByNoticeIdOrderByIdAsc(noticeId)
                .stream()
                .map(NoticeFileResponseDto::from)
                .toList();

        // 이 공고를 정정한 공고가 있으면 가장 최신 판의 번호, 없으면 null
        Long correctedNoticeId = latestCorrectionId(noticeId);

        return NoticeDetailResponseDto.of(notice, correctedNoticeId, supplies, files);
    }

    // 정정공고는 바로 앞 판을 가리키므로(원공고 <- 1차 정정 <- 2차 정정), 가리키는 공고를 끝까지 따라가 최신 판을 찾는다.
    Long latestCorrectionId(Long noticeId) {
        Long latest = null;
        Long current = noticeId;
        for (int step = 0; step < 20; step++) { // 잘못 이어진 자료가 있어도 끝없이 돌지 않게 20번까지만
            Long next = noticeRepository.findFirstByOriginalNoticeIdOrderByPostDateDesc(current)
                    .map(Notice::getId)
                    .orElse(null);
            if (next == null || next.equals(noticeId)) {
                break;
            }
            latest = next;
            current = next;
        }
        return latest;
    }

    // 공고 하나의 자격 조건(원문 근거·쪽수 포함)을 조회한다.
    @Transactional(readOnly = true)
    public NoticeRulesResponseDto getNoticeRules(Long noticeId) {
        // 없는 번호면 404. 공고는 있는데 조건이 0줄이면 빈 목록과 추출 상태를 그대로 내려준다
        Notice notice = findVisibleNotice(noticeId);

        return new NoticeRulesResponseDto(
                notice.getId(),
                notice.getExtractStatus(),
                noticeExtractRepository.findRules(noticeId));
    }

    // 지역별 공고 수를 조회한다. 공급 유형은 값이 있을 때만 거른다.
    // 접수 중 수는 목록과 같은 기준(오늘 0시)으로 세어, 접수 마감일이 지난 공고는 상태가 아직 안 바뀌었어도 빼고 센다
    @Transactional(readOnly = true)
    public List<RegionCountResponseDto> getRegionCounts(String supplyType) {
        return noticeRepository.countByRegion(blankToNull(supplyType), java.time.LocalDate.now().atStartOfDay());
    }

    // 빈 문자열("")이 오면 필터를 끄도록 null로 바꾼다.
    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value;
    }

    private Notice findVisibleNotice(Long noticeId) {
        return noticeRepository.findById(noticeId)
                .filter(notice -> !"SH".equals(notice.getSource())
                        || notice.getExtractStatus() == NoticeExtractStatus.APPROVED)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTICE_NOT_FOUND));
    }
}
