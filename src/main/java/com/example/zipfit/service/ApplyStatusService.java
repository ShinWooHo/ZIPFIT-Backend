package com.example.zipfit.service;

import com.example.zipfit.client.LhNoticeBoardClient;
import com.example.zipfit.dto.notice.NoticeApplyStatusResponseDto;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.ApplyStatusRepository;
import com.example.zipfit.repository.ApplyStatusRepository.NoticeStatusRow;
import com.example.zipfit.repository.NoticeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 공고의 신청현황 조회. LH 공지사항 글마다 묶어 최근 글부터 돌려준다.
 */
@Service
@RequiredArgsConstructor
public class ApplyStatusService {
    private final NoticeRepository noticeRepository;
    private final ApplyStatusRepository repository;

    @Transactional(readOnly = true)
    public NoticeApplyStatusResponseDto getStatus(Long noticeId) {
        if (!noticeRepository.existsById(noticeId)) {
            throw new BusinessException(ErrorCode.NOTICE_NOT_FOUND);
        }
        Map<Long, NoticeStatusRow> firstOfPost = new LinkedHashMap<>();
        Map<Long, List<NoticeApplyStatusResponseDto.Row>> rowsOfPost = new LinkedHashMap<>();
        for (NoticeStatusRow row : repository.findByNoticeId(noticeId)) {
            firstOfPost.putIfAbsent(row.postId(), row);
            rowsOfPost.computeIfAbsent(row.postId(), key -> new ArrayList<>())
                    .add(new NoticeApplyStatusResponseDto.Row(row.complexName(), row.houseType(), row.groupName(),
                            row.recruitCount(), row.applicantCount(), rate(row.applicantCount(), row.recruitCount())));
        }
        List<NoticeApplyStatusResponseDto.Post> posts = firstOfPost.values().stream()
                .map(post -> new NoticeApplyStatusResponseDto.Post(post.title(), post.postedDate(),
                        LhNoticeBoardClient.viewUrl(post.bbsSn(), post.sysCd()), post.stage(), post.basis(),
                        rowsOfPost.get(post.postId())))
                .toList();
        return new NoticeApplyStatusResponseDto(noticeId, posts);
    }

    // 신청자 수 ÷ 모집 인원. 모집 인원을 모르거나 0이면 계산하지 않는다
    static BigDecimal rate(Integer applicants, Integer recruit) {
        if (applicants == null || recruit == null || recruit <= 0) {
            return null;
        }
        return BigDecimal.valueOf(applicants).divide(BigDecimal.valueOf(recruit), 2, RoundingMode.HALF_UP);
    }
}
