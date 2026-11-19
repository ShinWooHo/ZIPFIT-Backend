package com.example.zipfit.service;

import com.example.zipfit.domain.Notice;
import com.example.zipfit.dto.notice.*;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.NoticeFileRepository;
import com.example.zipfit.repository.NoticeRepository;
import com.example.zipfit.repository.SupplyUnitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    // 공고 목록을 최신 게시일 순으로 페이지 단위로 조회한다.
    @Transactional(readOnly = true)
    public NoticePageResponseDto getNoticeList(String supplyType, String region, int page, int size) {
        // 음수 페이지나 너무 큰 size가 들어와도 안전한 범위로 맞춘다.
        int safePage = Math.max(page - 1, 0);
        int safeSize = Math.min(Math.max(size, 0), MAX_PAGE_SIZE);

        // 게시일이 같으면 공고 번호로 한 번 더 정렬해 페이지끼리 순서가 섞이지 않게 한다.
        Sort sort = Sort.by(Sort.Direction.DESC, "postDate")
                .and(Sort.by(Sort.Direction.DESC, "id"));
        Pageable pageable = PageRequest.of(safePage, safeSize, sort);

        var result = noticeRepository
                .findNoticeList(blankToNull(supplyType), blankToNull(region), pageable)
                .map(FindAllNoticeResponseDto::from);
        return NoticePageResponseDto.from(result);
    }

    // 공고 하나의 상세(공급정보, 첨부, 정정공고 번호 포함)를 조회한다.
    @Transactional(readOnly = true)
    public NoticeDetailResponseDto getNoticeDetail(Long noticeId) {
        // 없는 번호면 404 에러로 끝냄
        Notice notice = noticeRepository.findById(noticeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTICE_NOT_FOUND));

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

        // 이 공고를 정정한 공고가 있으면 그 번호, 없으면 null
        Long correctedNoticeId = noticeRepository
                .findFirstByOriginalNoticeIdOrderByPostDateDesc(noticeId)
                .map(Notice::getId)
                .orElse(null);

        return NoticeDetailResponseDto.of(notice, correctedNoticeId, supplies, files);
    }

    // 빈 문자열("")이 오면 필터를 끄도록 null로 바꾼다.
    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value;
    }
}