package com.example.zipfit.service;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.example.zipfit.domain.Notice;
import com.example.zipfit.domain.NoticeFile;
import com.example.zipfit.repository.NoticeFileRepository;
import com.example.zipfit.repository.NoticeRepository;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 받아 둔 공고문 pdf에서 인터넷 접수 마감 시각을 읽어 notice.apply_deadline에 저장한다.
// 모델을 부르지 않아 비용이 없고, 돌 때마다 접수마감 전 공고를 다시 읽어 같은 결과로 덮어쓴다(여러 번 돌려도 됨)
@Slf4j
@Service
@RequiredArgsConstructor
public class NoticeDeadlineJob {
    private final NoticeFileRepository noticeFileRepository;
    private final NoticeRepository noticeRepository;
    private final NoticePdfTextExtractor textExtractor;

    // 확인한 공고 수, 그중 마감 시각을 찾은 공고 수
    public record Summary(int checked, int found) {
    }

    public Summary readOpen() {
        List<NoticeFile> files = noticeFileRepository.findLhOpenPdfsWithEndDate(LhNoticeFileDownloadService.PDF_ROLES);
        Map<Long, List<NoticeFile>> byNotice = new LinkedHashMap<>(); // 공고마다 pdf 묶음
        for (NoticeFile file : files) {
            byNotice.computeIfAbsent(file.getNotice().getId(), id -> new ArrayList<>()).add(file);
        }

        int found = 0;
        for (List<NoticeFile> noticeFiles : byNotice.values()) {
            Notice notice = noticeFiles.get(0).getNotice();
            LocalDateTime deadline = deadlineOf(notice, noticeFiles);
            if (deadline != null) {
                found++;
            }
            if (!Objects.equals(notice.getApplyDeadline(), deadline)) { // 바뀐 것만, 마감 일시 칸만 저장
                noticeRepository.updateApplyDeadline(notice.getId(), notice.getApplyEndDate(), deadline);
            }
        }
        log.info("마감 시각 읽기: 공고 {}건 중 {}건 찾음", byNotice.size(), found);
        return new Summary(byNotice.size(), found);
    }

    // 공고의 pdf를 모두 읽어 가장 늦은 인터넷 마감 시각을 고른다. 하나도 못 찾으면 null.
    // 단지별로 공고문이 따로 붙은 공고는 pdf마다 시각이 다를 수 있는데, 이른 쪽을 고르면 아직 받는 공고가 마감으로 보인다
    private LocalDateTime deadlineOf(Notice notice, List<NoticeFile> files) {
        LocalDate endDate = notice.getApplyEndDate().toLocalDate();
        LocalTime latest = null;
        for (NoticeFile file : files) {
            Optional<NoticeDeadlineParser.Pick> pick = read(file)
                    .flatMap(text -> NoticeDeadlineParser.internetDeadline(text, endDate, notice.getApplyMethod()));
            if (pick.isPresent() && (latest == null || pick.get().time().isAfter(latest))) {
                latest = pick.get().time();
            }
        }
        return latest == null ? null : endDate.atTime(latest);
    }

    // pdf 글자 전체. 못 읽으면 비워 두고 그 pdf만 건너뛴다
    private Optional<String> read(NoticeFile file) {
        try {
            StringBuilder text = new StringBuilder();
            for (NoticePdfTextExtractor.PageText page : textExtractor.extract(Path.of(file.getServerPath()))) {
                text.append(page.text()).append('\n');
            }
            return Optional.of(text.toString());
        } catch (IOException | RuntimeException e) {
            log.warn("마감 시각 읽기 실패: 파일 {} ({})", file.getId(), e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
