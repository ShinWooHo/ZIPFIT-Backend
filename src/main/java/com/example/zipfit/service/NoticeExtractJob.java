package com.example.zipfit.service;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.example.zipfit.domain.NoticeFile;
import com.example.zipfit.repository.NoticeFileRepository;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class NoticeExtractJob { // 받아 둔 pdf를 차례로 추출 (공고 1건마다 클로드 호출 비용이 듦)
    private final NoticeFileRepository noticeFileRepository;
    private final NoticeExtractRunner extractRunner;

    // 판정 대상 유형 공고 중 아직 추출하지 않은 것을 limit건까지 추출하고, 처리한 공고 수를 반환
    public int runPending(int limit) {
        List<NoticeFile> files = noticeFileRepository.findLhPdfsToExtract(
                NoticeExtractRunner.TARGET_AIS_TYPES, LhNoticeFileDownloadService.PDF_ROLES,
                PageRequest.of(0, limit * 2)); // 공고문과 정정공고문이 같이 있는 공고가 있어 넉넉히 읽음
        return runFiles(files, limit);
    }

    public int runPendingSh(int limit) {
        return runFiles(noticeFileRepository.findCollectedShPdfsToExtract(PageRequest.of(0, limit)), limit);
    }

    private int runFiles(List<NoticeFile> files, int limit) {
        Map<Long, NoticeFile> latest = new LinkedHashMap<>(); // 공고마다 pdf 하나만 추출
        for (NoticeFile file : files) {
            latest.merge(file.getNotice().getId(), file, NoticeExtractJob::better);
        }

        int done = 0;
        for (Map.Entry<Long, NoticeFile> entry : latest.entrySet()) {
            if (done == limit) {
                break;
            }
            extractRunner.run(entry.getKey(), Path.of(entry.getValue().getServerPath())); // 끝나면 PENDING에서 벗어남
            done++;
            log.info("추출 {}/{} 공고 {}", done, Math.min(limit, latest.size()), entry.getKey());
        }
        return done;
    }

    // 한 공고에 pdf가 여러 개일 때 추출할 하나를 고름: 요약본이 아닌 것 > 정정공고문 > 나중에 올라온 것
    // (단지별로 공고문이 따로 붙은 공고는 그중 하나만 추출됨)
    static NoticeFile better(NoticeFile current, NoticeFile next) {
        if (isSummary(current) != isSummary(next)) {
            return isSummary(current) ? next : current;
        }
        if (isCorrection(current) != isCorrection(next)) {
            return isCorrection(next) ? next : current;
        }
        return next.getId() > current.getId() ? next : current;
    }

    // 파일 이름에 "요약"이 있으면 자격 조건 표가 빠진 요약 공고문
    private static boolean isSummary(NoticeFile file) {
        return file.getFileName() != null && file.getFileName().contains("요약");
    }

    private static boolean isCorrection(NoticeFile file) {
        return file.getFileRole() != null && file.getFileRole().startsWith("정정");
    }
}
