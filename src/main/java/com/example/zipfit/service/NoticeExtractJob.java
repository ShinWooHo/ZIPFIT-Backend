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

        Map<Long, NoticeFile> latest = new LinkedHashMap<>(); // 공고마다 가장 나중에 올라온 파일(정정공고문) 하나만
        for (NoticeFile file : files) {
            latest.put(file.getNotice().getId(), file);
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
}
