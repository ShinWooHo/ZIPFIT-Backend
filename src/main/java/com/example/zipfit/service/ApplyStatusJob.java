package com.example.zipfit.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

import com.example.zipfit.client.LhNoticeBoardClient;
import com.example.zipfit.client.LhNoticeBoardClient.Attachment;
import com.example.zipfit.client.LhNoticeBoardClient.Post;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.ApplyStatusRepository;
import com.example.zipfit.repository.ApplyStatusRepository.PostRecord;
import com.example.zipfit.repository.ApplyStatusRepository.StatusRow;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * LH 공지사항에서 신청(접수)현황 글을 찾아 첨부 pdf의 숫자를 공고에 붙인다.
 * 실시간 경쟁률이 아니다: LH가 접수일 전후로 글을 올릴 때만 생기고, 올리지 않는 공고는 숫자가 없다.
 * 예약 실행(NoticeScheduler)이 1시간마다 부르고, 관리자가 직접 실행할 수도 있다(글 1건마다 LH 요청 2번과 Claude 호출 1번).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApplyStatusJob {
    // 신청 숫자가 실릴 만한 글 제목
    private static final Pattern STATUS_TITLE = Pattern.compile("현황|접수결과|접수 결과|신청결과|신청 결과|청약률|청약율|경쟁률");
    private static final int WINDOW_DAYS = 7; // 목록은 한 번에 100건까지라 기간을 나눠 부른다
    private static final int LIST_LIMIT = 100; // 목록 한 번에 오는 최대 건수(LhNoticeBoardClient의 listCo)
    private static final long PAUSE_MILLIS = 1000; // LH 요청 사이 쉬는 시간

    private final LhNoticeBoardClient board;
    private final ApplyStatusExtractService extractService;
    private final ApplyStatusRepository repository;

    @Value("${zipfit.lh-file-download.directory:./data/private/lh-notice-files}") // 공고문 pdf와 같은 비공개 폴더
    private String privateDirectory;

    private final AtomicBoolean running = new AtomicBoolean();

    // candidates: 제목으로 고른 글 수, processed: 이번에 처리한 글 수, rows: 공고에 붙인 숫자 줄 수
    public record Summary(int candidates, int processed, int saved, int noMatch, int noData, int unsupported,
                          int review, int error, int rows, long inputTokens, long outputTokens) {
    }

    // 최근 days일 동안 올라온 신청현황 글 중 아직 처리하지 않은 것을 limit건까지 처리. 이미 돌고 있으면 409
    public Summary collect(int days, int limit) {
        if (!running.compareAndSet(false, true)) {
            throw new BusinessException(ErrorCode.APPLY_STATUS_COLLECT_RUNNING);
        }
        try {
            return collectPosts(days, limit);
        } catch (IOException e) {
            log.warn("신청현황 목록 받기 실패: {}", e.getClass().getSimpleName());
            throw new BusinessException(ErrorCode.DATA_UNAVAILABLE);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.DATA_UNAVAILABLE);
        } finally {
            running.set(false);
        }
    }

    private Summary collectPosts(int days, int limit) throws IOException, InterruptedException {
        Set<String> processed = repository.findProcessedBbsSns();
        List<Post> targets = new ArrayList<>();
        LocalDate today = LocalDate.now();
        for (LocalDate to = today; to.isAfter(today.minusDays(days)); to = to.minusDays(WINDOW_DAYS)) {
            LocalDate from = to.minusDays(WINDOW_DAYS - 1L);
            if (from.isBefore(today.minusDays(days - 1L))) {
                from = today.minusDays(days - 1L);
            }
            for (Post post : listAll(from, to)) {
                if (isStatusPost(post) && targets.stream().noneMatch(t -> t.bbsSn().equals(post.bbsSn()))) {
                    targets.add(post);
                }
            }
        }

        List<ApplyStatusMatcher.Candidate> candidates = repository.findComplexes().stream()
                .map(c -> new ApplyStatusMatcher.Candidate(c.noticeId(), c.noticeDate(), c.complexName(), c.title()))
                .toList();
        int[] count = new int[8]; // processed, saved, noMatch, noData, unsupported, review, error, rows
        long inputTokens = 0;
        long outputTokens = 0;
        for (Post post : targets) {
            if (count[0] >= limit) {
                break;
            }
            if (processed.contains(post.bbsSn())) {
                continue;
            }
            count[0]++;
            try {
                Handled handled = handle(post, candidates);
                inputTokens += handled.inputTokens();
                outputTokens += handled.outputTokens();
                count[7] += handled.rows();
                switch (handled.result()) {
                    case "SAVED" -> count[1]++;
                    case "NO_MATCH" -> count[2]++;
                    case "NO_DATA" -> count[3]++;
                    case "UNSUPPORTED" -> count[4]++;
                    case "REVIEW" -> count[5]++;
                    default -> count[6]++;
                }
                log.info("신청현황 글 {} {} (줄 {})", post.bbsSn(), handled.result(), handled.rows());
            } catch (IOException | RuntimeException e) { // 글 하나가 실패해도 나머지는 계속. 저장하지 않아 다음에 다시 시도
                count[6]++;
                log.warn("신청현황 글 {} 처리 실패: {}", post.bbsSn(), e.getClass().getSimpleName());
            }
            Thread.sleep(PAUSE_MILLIS);
        }
        return new Summary(targets.size(), count[0], count[1], count[2], count[3], count[4], count[5], count[6],
                count[7], inputTokens, outputTokens);
    }

    // 기간 안의 글 전부. 목록이 한도(100건)까지 차서 오면 뒤가 잘렸을 수 있어 기간을 반으로 나눠 다시 받는다
    private List<Post> listAll(LocalDate from, LocalDate to) throws IOException, InterruptedException {
        List<Post> posts = board.list(from, to);
        Thread.sleep(PAUSE_MILLIS);
        if (posts.size() < LIST_LIMIT || !from.isBefore(to)) {
            return posts;
        }
        LocalDate middle = from.plusDays(java.time.temporal.ChronoUnit.DAYS.between(from, to) / 2);
        List<Post> all = new ArrayList<>(listAll(middle.plusDays(1), to));
        all.addAll(listAll(from, middle));
        return all;
    }

    // 임대주택 글이고, 제목이 신청현황 모양이고, 첨부가 있는 글만. 서비스가 다루지 않는 유형의 글은 읽지 않는다
    static boolean isStatusPost(Post post) {
        String type = post.housingType() == null ? "" : post.housingType();
        return post.hasFile() && (type.contains("임대") || type.contains("행복주택"))
                && !type.contains("상가") && !type.contains("용지")
                && !isUntargetedType(type)
                && STATUS_TITLE.matcher(post.title()).find();
    }

    // 영구임대·공공임대(5년·10년·50년)·집주인임대 글. 이 유형 공고는 단지 정보를 받지 않아 숫자를 붙일 공고가 없다
    // 통합공공임대는 다루는 유형이라 남긴다
    static boolean isUntargetedType(String type) {
        return type.contains("영구임대") || type.contains("집주인")
                || (type.contains("공공임대") && !type.contains("통합"));
    }

    private record Handled(String result, int rows, int inputTokens, int outputTokens) {
    }

    private Handled handle(Post post, List<ApplyStatusMatcher.Candidate> candidates)
            throws IOException, InterruptedException {
        List<Attachment> attachments = board.attachments(post.bbsSn(), post.sysCd());
        // pdf가 있으면 pdf, 없으면 hwpx·xlsx. 옛 형식(hwp, xls)만 있는 글은 읽지 않는다
        Attachment pdf = attachments.stream()
                .filter(a -> a.fileName().toLowerCase().endsWith(".pdf")).findFirst()
                .or(() -> attachments.stream().filter(a -> ApplyStatusFileReader.isSupported(a.fileName())).findFirst())
                .orElse(null);
        if (attachments.isEmpty()) {
            // 목록에는 첨부가 있다고 나온 글이다. 점검 화면 같은 일시적인 응답일 수 있어 저장하지 않고 다음에 다시 본다
            return new Handled("ERROR", 0, 0, 0);
        }
        if (pdf == null) {
            repository.save(record(post, attachments.getFirst().fileName(), null, null, null, "UNSUPPORTED", null),
                    List.of());
            return new Handled("UNSUPPORTED", 0, 0, 0);
        }
        String extension = pdf.fileName().substring(pdf.fileName().lastIndexOf('.')).toLowerCase(); // .pdf .hwpx .xlsx
        Path directory = Path.of(privateDirectory, "apply-status").toAbsolutePath().normalize();
        Files.createDirectories(directory);
        Path file = directory.resolve("post-" + post.bbsSn() + "-" + pdf.fileId() + extension); // 숫자로만 이름을 지음
        byte[] bytes;
        if (Files.exists(file)) { // 이미 받아 둔 파일은 LH에서 다시 받지 않는다
            bytes = Files.readAllBytes(file);
        } else {
            Thread.sleep(PAUSE_MILLIS);
            bytes = board.download(pdf.fileId());
        }
        String head = new String(bytes, 0, Math.min(bytes.length, 5), java.nio.charset.StandardCharsets.ISO_8859_1);
        if (!head.startsWith(".pdf".equals(extension) ? "%PDF-" : "PK")) {
            // 이름과 내용이 다른 파일(오류 화면 등). 일시적일 수 있어 저장하지 않고 다음에 다시 받는다
            return new Handled("ERROR", 0, 0, 0);
        }
        Files.write(file, bytes);

        ApplyStatusExtractService.Outcome outcome = extractService.extract(file, pdf.fileName(), post.title());
        if ("ERROR".equals(outcome.result())) { // 호출 실패는 저장하지 않아 다음 실행에서 다시 시도
            return new Handled("ERROR", 0, outcome.inputTokens(), outcome.outputTokens());
        }
        if (!"OK".equals(outcome.result())) {
            repository.save(record(post, pdf.fileName(), null, null, null, "REVIEW", null), List.of());
            return new Handled("REVIEW", 0, outcome.inputTokens(), outcome.outputTokens());
        }
        ApplyStatusExtraction extraction = outcome.extraction();
        LocalDate announceDate = ApplyStatusExtractService.parseDate(extraction.announceDate());
        List<StatusRow> rows = new ArrayList<>();
        // 단지가 하나뿐인 파일인데 단지명으로 못 찾으면 글 제목에 적힌 단지명으로 한 번 더 찾는다
        boolean oneComplex = extraction.rows().stream()
                .map(row -> ApplyStatusMatcher.normalize(row.complex())).distinct().count() == 1;
        Long byTitle = oneComplex ? ApplyStatusMatcher.matchByTitle(post.title(),
                extraction.rows().getFirst().complex(), announceDate, post.postedDate(), candidates) : null;
        for (ApplyStatusExtraction.Row row : extraction.rows()) {
            Long noticeId = ApplyStatusMatcher.match(row.complex(), announceDate, post.postedDate(), post.title(),
                    candidates);
            if (noticeId == null) {
                noticeId = byTitle;
            }
            if (noticeId != null) {
                rows.add(new StatusRow(noticeId, NoticeExtractService.cut(row.complex().strip(), 100),
                        NoticeExtractService.cut(row.houseType().strip(), 100),
                        row.group() == null || row.group().isBlank() ? null : NoticeExtractService.cut(row.group().strip(), 100),
                        row.recruit() < 0 ? null : row.recruit(), row.applicants()));
            }
        }
        String result = extraction.rows().isEmpty() ? "NO_DATA" : rows.isEmpty() ? "NO_MATCH" : "SAVED";
        repository.save(record(post, pdf.fileName(), announceDate, extraction.stage(),
                extraction.basis() == null || extraction.basis().isBlank() ? null
                        : NoticeExtractService.cut(extraction.basis().strip(), 100),
                result, outcome.model()), rows);
        return new Handled(result, rows.size(), outcome.inputTokens(), outcome.outputTokens());
    }

    private static PostRecord record(Post post, String fileName, LocalDate announceDate, String stage, String basis,
                                     String result, String model) {
        return new PostRecord(post.bbsSn(), post.sysCd(), NoticeExtractService.cut(post.title(), 300),
                NoticeExtractService.cut(post.housingType(), 40), post.postedDate(),
                NoticeExtractService.cut(fileName, 300), announceDate, stage, basis, result, model);
    }
}
