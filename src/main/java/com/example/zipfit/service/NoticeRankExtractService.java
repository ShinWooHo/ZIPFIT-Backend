package com.example.zipfit.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.example.zipfit.client.NoticeExtractClient;
import com.example.zipfit.domain.SupplyUnit;
import com.example.zipfit.repository.NoticeRankRepository;
import com.example.zipfit.repository.NoticeRankRepository.RankRule;
import com.example.zipfit.repository.SupplyUnitRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/**
 * 공고문에서 입주자 선정 순위 기준만 따로 뽑아 notice_rank_rule에 저장한다.
 * 자격 조건 추출(NoticeExtractService)과 호출을 나눈 이유: 순위는 신청 자격이 아니라 당첨 우선순위라서
 * 자격 조건 줄에 섞으면 순위 밖인 사람이 신청 불가로 판정된다. 이미 승인된 조건은 건드리지 않고 순위만 더한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NoticeRankExtractService {
    static final int REGIONS_LENGTH = 500; // notice_rank_rule.regions 칸 길이
    static final int TEXT_LENGTH = 300; // notice_rank_rule.rule_text 칸 길이
    static final int SEGMENT_LENGTH = 50; // notice_rank_rule.segment 칸 길이
    static final int MAX_COMPLEXES = 30; // 단지가 이보다 많으면(전세임대의 지역 목록 등) 단지별로 나누지 않는다
    // 선착순뿐 아니라 접수순, 동호지정 순번 추첨처럼 순위를 나누지 않는 공고를 모두 가리키는 문장
    static final String FIRST_COME_TEXT = "일반공급 순위를 나누지 않고 선착순·접수순 등으로 계약하는 공고입니다. 아래 공고문 문장을 확인해 주세요.";

    private final NoticePdfTextExtractor textExtractor;
    private final NoticeExtractClient client;
    private final JsonMapper jsonMapper;
    private final NoticeRankRepository repository;
    private final SupplyUnitRepository supplyUnitRepository;

    @Value("${zipfit.lh-file-download.directory:./data/private/lh-notice-files}") // pdf와 같은 비공개 폴더
    private String privateDirectory;

    // 실행 결과: 저장했는지와 토큰 사용량
    public record Outcome(String result, int inputTokens, int outputTokens) {
    }

    // haiku → 검증 실패면 sonnet. 둘 다 검증에 실패하면 확인 필요 표시 줄을 남겨 다시 부르지 않는다.
    // API 호출 자체가 실패했으면 아무것도 저장하지 않아 다음 실행에서 다시 시도한다.
    // pdfs는 보통 하나. 단지별로 공고문이 따로 붙은 공고는 여럿이고, 한 번의 호출에 같이 보낸다
    public Outcome run(long noticeId, List<Path> pdfs) {
        List<NoticeRankPrompt.Complex> found = complexes(noticeId);
        List<NoticeRankPrompt.Complex> complexes = found.size() > MAX_COMPLEXES ? List.of() : found;
        List<String> names = complexes.stream().map(NoticeRankPrompt.Complex::name).toList();

        if (!client.hasApiKey()) { // 키가 없으면 부를 수 없음. 확인 필요로 저장하면 다시 뽑지 않게 되므로 저장하지 않는다
            keepRunLog(noticeId, "RANK-FIRST", NoticeExtractClient.FIRST_MODEL, "ERROR API 키 없음");
            return new Outcome("ERROR", 0, 0);
        }
        List<NoticePdfTextExtractor.PageText> pages = new ArrayList<>(); // 검사에 쓸 원문. pdf가 여럿이면 이어 붙임
        try {
            for (Path pdf : pdfs) {
                pages.addAll(textExtractor.extract(pdf));
            }
        } catch (IOException | RuntimeException e) { // pdf 파일을 못 읽음. 저장하지 않고 다음 실행에서 다시 시도
            log.warn("공고 {} 순위 추출용 pdf 읽기 실패: {}", noticeId, e.getClass().getSimpleName());
            keepRunLog(noticeId, "RANK-FIRST", NoticeExtractClient.FIRST_MODEL, "ERROR " + e.getClass().getSimpleName());
            return new Outcome("ERROR", 0, 0);
        }
        if (textExtractor.isUnreadable(pages)) { // 이미지 pdf, API는 부르지 않음
            keepRunLog(noticeId, "RANK-FIRST", NoticeExtractClient.FIRST_MODEL, "SKIP 글자를 읽을 수 없는 PDF");
            repository.replace(noticeId, null, List.of(marker("REVIEW", "공고문 글자를 읽을 수 없어 순위를 확인하지 못했습니다.", null, null)));
            return new Outcome("REVIEW", 0, 0);
        }
        String source = NoticeExtractService.compact(pages.stream()
                .map(NoticePdfTextExtractor.PageText::text)
                .reduce("", String::concat));

        int inputTokens = 0;
        int outputTokens = 0;
        boolean callFailed = false;
        boolean several = pdfs.size() > 1;
        // pdf가 여럿일 때: 검사는 통과했지만 순위 줄이 없는 단지가 남은 답. 다음 모델도 못 채우면 이것을 저장한다
        List<RankRule> partial = null;
        String partialModel = null;
        String[][] attempts = {{NoticeExtractClient.FIRST_MODEL, "FIRST"}, {NoticeExtractClient.RETRY_MODEL, "RETRY"}};
        for (String[] attempt : attempts) {
            String model = attempt[0];
            String stage = "RANK-" + attempt[1];
            List<RankRule> passed = null; // 검사를 통과한 줄. 저장은 try 밖에서 해서 DB 오류를 검증 실패로 착각하지 않는다
            try {
                NoticeExtractClient.ExtractAnswer answer = several
                        ? client.send(model, pdfs, NoticeRankPrompt.promptForSeveralFiles(complexes), NoticeRankSchema.schema(names))
                        : client.send(model, pdfs.get(0), NoticeRankPrompt.prompt(complexes), NoticeRankSchema.schema(names));
                inputTokens += answer.inputTokens();
                outputTokens += answer.outputTokens();
                keepAnswer(noticeId, stage, answer.text());

                NoticeRankExtraction extraction = jsonMapper.readValue(answer.text(), NoticeRankExtraction.class);
                List<String> problems = check(extraction, source, names);
                // 공고문을 하나만 읽을 때는 다른 파일에만 나오는 단지가 있을 수 있어 보지 않는다
                List<String> uncovered = several && problems.isEmpty() ? uncoveredComplexes(extraction, names) : List.of();
                keepRunLog(noticeId, stage, model, (problems.isEmpty() ? "PASS " : "FAIL ") + extraction.selection()
                        + " 순위 줄 " + (extraction.ranks() == null ? 0 : extraction.ranks().size())
                        + (problems.isEmpty() ? "" : " | " + problems)
                        + (uncovered.isEmpty() ? "" : " | 순위 줄이 없는 단지 " + uncovered));
                if (problems.isEmpty()) {
                    List<RankRule> rules = several ? withoutPages(toRules(extraction)) : toRules(extraction);
                    if (uncovered.isEmpty()) {
                        passed = rules;
                    } else if (partial == null) {
                        partial = rules;
                        partialModel = model;
                    }
                }
            } catch (RestClientException | IOException e) { // 메시지에 요청 내용이 섞일 수 있어 종류 이름만 남김
                callFailed = true;
                log.warn("공고 {} {} 순위 추출 호출 실패: {}", noticeId, stage, e.getClass().getSimpleName());
                keepRunLog(noticeId, stage, model, "ERROR " + e.getClass().getSimpleName());
            } catch (RuntimeException e) {
                log.warn("공고 {} {} 순위 추출 실패: {}", noticeId, stage, e.getClass().getSimpleName());
                keepRunLog(noticeId, stage, model, "ERROR " + e.getClass().getSimpleName());
            }
            if (passed != null) {
                repository.replace(noticeId, model, passed);
                return new Outcome("PASS", inputTokens, outputTokens);
            }
        }
        if (partial != null) { // 모든 단지를 채운 답은 없지만 나머지 단지의 줄은 쓸 수 있다 (빠진 단지는 화면에서 확인 필요로 나옴)
            repository.replace(noticeId, partialModel, partial);
            return new Outcome("PASS", inputTokens, outputTokens);
        }
        if (callFailed) {
            return new Outcome("ERROR", inputTokens, outputTokens);
        }
        repository.replace(noticeId, null, List.of(marker("REVIEW", "순위 기준을 자동으로 확인하지 못했습니다. 공고문을 확인해 주세요.", null, null)));
        return new Outcome("REVIEW", inputTokens, outputTokens);
    }

    // 단지별로 줄을 나눈 답에서 순위 줄이 하나도 없는 단지. 모든 단지에 적용되는 줄(ALL)이 있거나 단지 목록이 없으면 빈 목록
    static List<String> uncoveredComplexes(NoticeRankExtraction extraction, List<String> complexNames) {
        if (!"RANKED".equals(extraction.selection()) || extraction.ranks() == null) {
            return List.of();
        }
        Set<String> covered = extraction.ranks().stream()
                .map(NoticeRankExtraction.Rank::complex)
                .collect(java.util.stream.Collectors.toSet());
        if (covered.contains(NoticeRankSchema.ALL_COMPLEXES)) {
            return List.of();
        }
        return complexNames.stream().filter(name -> !covered.contains(name)).toList();
    }

    // 공급정보에서 단지 이름과 주소를 한 번씩만
    private List<NoticeRankPrompt.Complex> complexes(long noticeId) {
        Map<String, String> byName = new LinkedHashMap<>();
        for (SupplyUnit unit : supplyUnitRepository.findByNoticeIdOrderByIdAsc(noticeId)) {
            String name = unit.getComplexName();
            if (name == null || name.isBlank()) {
                continue;
            }
            byName.merge(name, unit.getLocation() == null ? "" : unit.getLocation(),
                    (before, next) -> before.isBlank() ? next : before);
        }
        return byName.entrySet().stream()
                .map(e -> new NoticeRankPrompt.Complex(e.getKey(), e.getValue()))
                .toList();
    }

    // 모델 답을 저장해도 되는지 검사. 문제가 하나라도 있으면 저장하지 않는다
    static List<String> check(NoticeRankExtraction extraction, String compactSource, List<String> complexNames) {
        List<String> problems = new ArrayList<>();
        List<NoticeRankExtraction.Rank> ranks = extraction.ranks() == null ? List.of() : extraction.ranks();
        String selection = extraction.selection();
        if (selection == null || !NoticeRankSchema.SELECTIONS.contains(selection)) {
            problems.add("선정 방식을 알 수 없음: " + selection);
            return problems;
        }
        if ("RANKED".equals(selection) && ranks.isEmpty()) {
            problems.add("순위로 뽑는다고 했는데 순위 줄이 없음");
        }
        if (!"RANKED".equals(selection) && !ranks.isEmpty()) {
            problems.add("순위로 뽑지 않는다고 했는데 순위 줄이 있음");
        }
        if ("FIRST_COME".equals(selection) && !NoticeExtractService.isQuoted(extraction.selectionQuote(), compactSource)) {
            problems.add("선착순 근거 문구가 원문에 없음: " + extraction.selectionQuote());
        }
        for (NoticeRankExtraction.Rank rank : ranks) {
            String where = "(" + rank.complex() + " " + rank.rankNo() + "순위)";
            if (rank.rankNo() == null || rank.rankNo() < 1 || rank.rankNo() > 9) {
                problems.add("순위 숫자가 범위 밖 " + where);
            }
            if (rank.complex() == null
                    || !(NoticeRankSchema.ALL_COMPLEXES.equals(rank.complex()) || complexNames.contains(rank.complex()))) {
                problems.add("단지 목록에 없는 이름 " + where);
            }
            String segment = rank.segment();
            if (segment == null || segment.isBlank() || segment.strip().length() > SEGMENT_LENGTH) {
                problems.add("계층 이름이 비었거나 너무 김 " + where);
            } else if (!NoticeRankSchema.ALL_SEGMENTS.equals(segment.strip())
                    && !compactSource.contains(NoticeExtractService.compact(segment))) {
                problems.add("공고문에 없는 계층 이름 " + where + ": " + segment);
            }
            if (!validArea(rank.areaFrom()) || !validArea(rank.areaBelow())
                    || (positive(rank.areaFrom()) && positive(rank.areaBelow())
                    && rank.areaFrom().compareTo(rank.areaBelow()) >= 0)) {
                problems.add("면적 범위가 이상함 " + where);
            }
            if (!NoticeExtractService.isQuoted(rank.quote(), compactSource)) {
                problems.add("근거 문구가 원문에 없음 " + where + ": " + rank.quote());
            }
            String kind = rank.kind();
            if (kind == null || !NoticeRankSchema.KINDS.contains(kind)) {
                problems.add("기준 종류를 알 수 없음 " + where);
            } else if ("RESIDENCE".equals(kind) || "PLACE".equals(kind)) {
                problems.addAll(checkRegions(rank, compactSource, where));
                if ("PLACE".equals(kind) && (rank.text() == null || rank.text().isBlank())) {
                    problems.add("기준 문장이 빔 " + where); // 거주지 말고 무엇을 인정하는지는 문장에만 있다
                }
                // PLACE는 거주지가 그 지역이면 그 순위로 계산한다. 직장만 보는 순위를 PLACE로 받으면 틀린 순위가 나간다
                if ("PLACE".equals(kind) && !mentionsResidence(rank.quote(), rank.rankNo(), compactSource)) {
                    problems.add("거주지를 인정한다는 말이 근거 문구에 없음 " + where);
                }
            } else if ("SUBSCRIPTION".equals(kind)) {
                if (rank.minCount() == null || rank.minCount() < 1 || rank.minCount() > 600) {
                    problems.add("청약 납입 횟수가 범위 밖 " + where);
                } else if (rank.quote() == null || !rank.quote().contains(String.valueOf(rank.minCount()))) {
                    problems.add("근거 문구에 없는 청약 납입 횟수 " + where + ": " + rank.minCount());
                }
            } else if (rank.text() == null || rank.text().isBlank()) {
                problems.add("기준 문장이 빔 " + where);
            }
            // "앞 순위에 해당하지 않는 사람"은 1순위가 될 수 없다. 1순위로 받으면 모두가 1순위로 계산된다
            if ("REST".equals(kind) && rank.rankNo() != null && rank.rankNo() < 2) {
                problems.add("앞 순위가 없는데 나머지 순위임 " + where);
            }
        }
        // 공통 줄(ALL)과 계층 줄이 섞이면 계층에 들지 않는 신청자의 순위를 계산할 수 없다
        boolean common = ranks.stream().anyMatch(rank -> rank.segment() != null
                && NoticeRankSchema.ALL_SEGMENTS.equals(rank.segment().strip()));
        if (common && ranks.stream().anyMatch(rank -> rank.segment() != null
                && !NoticeRankSchema.ALL_SEGMENTS.equals(rank.segment().strip()))) {
            problems.add("모든 신청자 공통 줄과 계층별 줄이 섞여 있음");
        }
        // 공고문에 "1순위"가 적혀 있는데 순위 기준이 없다고 답하면 다시 읽힌다
        if ("NOT_STATED".equals(selection) && compactSource.contains("1순위")) {
            problems.add("공고문에 1순위가 적혀 있는데 순위 기준이 없다고 함");
        }
        problems.addAll(checkBorrowedQuotes(ranks, compactSource));
        problems.addAll(checkSegmentSections(ranks, compactSource));
        problems.addAll(checkPriorSystem(extraction, ranks, compactSource));
        return problems;
    }

    // 순위 체계 둘을 차례로 적용하는 공고(예: 입주자격완화 순위 → 일반공급 순위 → 추첨)는 두 체계의 순위 숫자가 겹친다.
    // 한 목록에 섞어 받으면 계산이 두 체계를 같은 순위의 대안 조건으로 읽으므로, 먼저 적용되는 체계는 안내 문장으로만 받는다
    private static List<String> checkPriorSystem(NoticeRankExtraction extraction, List<NoticeRankExtraction.Rank> ranks,
                                                 String compactSource) {
        List<String> problems = new ArrayList<>();
        boolean noted = extraction.priorNote() != null && !extraction.priorNote().isBlank();
        if (noted && !NoticeExtractService.isQuoted(extraction.priorQuote(), compactSource)) {
            problems.add("먼저 적용되는 순위 체계의 근거 문구가 원문에 없음: " + extraction.priorQuote());
        }
        if (!"RANKED".equals(extraction.selection())) {
            return problems;
        }
        problems.addAll(checkMixedKinds(ranks)); // 공고문 표현과 상관없이 모든 공고에서 본다
        String prior = priorSystemOf(compactSource);
        if (prior == null) {
            return problems;
        }
        if (!noted) {
            problems.add("순위 체계가 둘인 공고인데 먼저 적용되는 체계의 안내가 없음");
        }
        // 지역·납입 횟수로 가르는 줄(나중에 적용되는 체계)이 있는 계층
        Set<String> computed = new HashSet<>();
        Set<String> segments = new HashSet<>();
        for (NoticeRankExtraction.Rank rank : ranks) {
            if (rank.segment() == null) {
                continue;
            }
            segments.add(rank.segment().strip());
            if (List.of("RESIDENCE", "PLACE", "SUBSCRIPTION").contains(rank.kind())) {
                computed.add(rank.segment().strip());
            }
        }
        if (computed.isEmpty()) {
            problems.add("순위 체계가 둘인 공고인데 일반공급 순위 줄이 없음");
        }
        // 먼저 적용되는 체계 다음에 바로 추첨하는 계층(나중 체계가 없는 계층)이 있는 공고는 그 계층의 줄도 있어야 한다
        if (hasPriorOnlySegment(compactSource, prior) && computed.containsAll(segments)) {
            problems.add("먼저 적용되는 순위만 있는 계층의 줄이 없음");
        }
        return problems;
    }

    // 서로 다른 순위 이름 둘이 화살표로 이어짐("입주자격완화순위→일반공급순위"). 순위 다음이 배점·추첨이면 체계는 하나다
    private static final Pattern SYSTEM_CHAIN = Pattern.compile("([가-힣]{2,12}순위)→([가-힣]{2,12}순위)");
    // "입주자격완화순위가 가장 우선적으로 적용되며"
    private static final Pattern SYSTEM_FIRST = Pattern.compile("([가-힣]{2,12}순위)[가이은는]?(?:가장)?(?:우선|먼저)(?:적으로)?적용");
    private static final Pattern SYSTEM_THEN_DRAW = Pattern.compile("([가-힣]{2,12}순위)→추첨");

    // 먼저 적용되는 순위 체계의 이름. 순위 체계가 하나뿐인 공고는 null.
    // 체계 이름을 정해 두지 않고 "이름이 다른 순위 둘을 차례로 적용한다"는 표현으로 찾는다
    static String priorSystemOf(String compactSource) {
        Matcher chain = SYSTEM_CHAIN.matcher(compactSource);
        while (chain.find()) {
            if (!sameSystem(chain.group(1), chain.group(2))) {
                return chain.group(1);
            }
        }
        Matcher first = SYSTEM_FIRST.matcher(compactSource);
        return first.find() ? first.group(1) : null;
    }

    // 띄어쓰기를 뺀 글에서는 이름이 앞 낱말과 붙어 읽히기도 해서, 끝이 같으면 같은 체계로 본다
    private static boolean sameSystem(String one, String other) {
        return one.endsWith(other) || other.endsWith(one);
    }

    // 먼저 적용되는 체계 다음에 바로 추첨한다고 적힌 곳이 있는지("입주자격완화순위→추첨")
    static boolean hasPriorOnlySegment(String compactSource, String prior) {
        Matcher draw = SYSTEM_THEN_DRAW.matcher(compactSource);
        while (draw.find()) {
            if (sameSystem(draw.group(1), prior)) {
                return true;
            }
        }
        return false;
    }

    // 같은 대상(단지·계층·면적)의 한 순위에 문장 기준(OTHER)과 지역·납입 횟수·나머지 기준이 같이 있으면
    // 서로 다른 순위 체계를 한 순위로 합친 것이다. 계산은 한 순위의 줄을 대안 조건으로 읽어서 틀린 순위가 나간다
    static List<String> checkMixedKinds(List<NoticeRankExtraction.Rank> ranks) {
        Set<String> problems = new LinkedHashSet<>();
        for (NoticeRankExtraction.Rank other : ranks) {
            if (!"OTHER".equals(other.kind()) || other.segment() == null) {
                continue;
            }
            for (NoticeRankExtraction.Rank rank : ranks) {
                if (rank.segment() != null && List.of("RESIDENCE", "PLACE", "SUBSCRIPTION", "REST").contains(rank.kind())
                        && Objects.equals(rank.rankNo(), other.rankNo())
                        && rank.segment().strip().equals(other.segment().strip())
                        && overlaps(rank, other)) {
                    problems.add("두 순위 체계가 한 계층에 섞여 있음 (" + other.segment() + " " + other.rankNo() + "순위)");
                }
            }
        }
        return List.copyOf(problems);
    }

    // 두 줄이 같은 단지·면적에 적용될 수 있는지. ALL과 면적 구분 없음은 어느 쪽과도 겹친다
    private static boolean overlaps(NoticeRankExtraction.Rank one, NoticeRankExtraction.Rank other) {
        boolean sameComplex = Objects.equals(one.complex(), other.complex())
                || NoticeRankSchema.ALL_COMPLEXES.equals(one.complex()) || NoticeRankSchema.ALL_COMPLEXES.equals(other.complex());
        boolean sameArea = wholeArea(one) || wholeArea(other)
                || (sameNumber(one.areaFrom(), other.areaFrom()) && sameNumber(one.areaBelow(), other.areaBelow()));
        return sameComplex && sameArea;
    }

    private static boolean wholeArea(NoticeRankExtraction.Rank rank) {
        return sameNumber(rank.areaFrom(), BigDecimal.ZERO) && sameNumber(rank.areaBelow(), BigDecimal.ZERO);
    }

    private static boolean sameNumber(BigDecimal one, BigDecimal other) {
        BigDecimal left = one == null ? BigDecimal.ZERO : one;
        BigDecimal right = other == null ? BigDecimal.ZERO : other;
        return left.compareTo(right) == 0;
    }

    private static final int SENTENCE_TAIL = 80; // 근거 문구 뒤로 같은 문장이라고 볼 글자 수

    // PLACE 줄의 근거에 거주지를 인정한다는 말이 있는지. 문장이 줄을 넘어가면 모델이 앞줄만 옮기므로
    // 원문에서 그 문구 바로 뒤(다음 순위가 시작하기 전까지)도 같이 본다. 문구가 여러 번 나오면 모두 그래야 한다.
    // 문장 안에는 "1순위에 해당되지 않는", "1순위 이외의"처럼 앞 순위를 가리키는 말이 나오므로 다음 순위 번호로만 끊는다
    static boolean mentionsResidence(String quote, Integer rankNo, String compactSource) {
        if (quote == null || quote.isBlank()) {
            return false;
        }
        if (quote.contains("거주")) {
            return true;
        }
        String compactQuote = NoticeExtractService.compact(quote);
        int at = compactSource.indexOf(compactQuote);
        if (at < 0) {
            return false;
        }
        for (; at >= 0; at = compactSource.indexOf(compactQuote, at + 1)) {
            int end = at + compactQuote.length();
            String tail = compactSource.substring(end, Math.min(compactSource.length(), end + SENTENCE_TAIL));
            int note = tail.indexOf('※'); // 순위 줄 뒤에 붙은 주석("※ 거주지는 …")은 그 순위의 문장이 아니다
            if (note >= 0) {
                tail = tail.substring(0, note);
            }
            int next = rankNo == null ? -1 : tail.indexOf((rankNo + 1) + "순위");
            if (next >= 0) {
                tail = tail.substring(0, next);
            }
            if (!tail.contains("거주")) {
                return false;
            }
        }
        return true;
    }

    // 계층별 줄의 근거 문구는 그 계층을 설명하는 절 안에 있어야 한다.
    // 문구가 나오는 자리마다 바로 앞에서 가장 가까이 적힌 계층 이름을 찾고, 그 이름이 줄의 계층인 자리가 하나는 있어야 한다
    private static List<String> checkSegmentSections(List<NoticeRankExtraction.Rank> ranks, String compactSource) {
        List<String> problems = new ArrayList<>();
        List<String> names = ranks.stream().map(NoticeRankExtraction.Rank::segment)
                .filter(segment -> segment != null && !NoticeRankSchema.ALL_SEGMENTS.equals(segment.strip()))
                .map(NoticeExtractService::compact).filter(name -> !name.isEmpty()).distinct().toList();
        if (names.size() < 2) {
            return problems; // 계층이 하나뿐이면 헷갈릴 다른 절이 없다
        }
        for (NoticeRankExtraction.Rank rank : ranks) {
            String quote = NoticeExtractService.compact(rank.quote());
            if (quote.isEmpty() || rank.segment() == null || NoticeRankSchema.ALL_SEGMENTS.equals(rank.segment().strip())) {
                continue;
            }
            String own = NoticeExtractService.compact(rank.segment());
            boolean inOwnSection = false;
            boolean quoted = false;
            for (int at = compactSource.indexOf(quote); at >= 0 && !inOwnSection; at = compactSource.indexOf(quote, at + 1)) {
                quoted = true;
                String nearest = null;
                int nearestAt = -1;
                for (String name : names) { // 같은 자리에서 끝나면 긴 이름을 고른다("청년"보다 "청년 계층")
                    int last = compactSource.lastIndexOf(name, at - 1);
                    if (last >= 0 && (last + name.length() > nearestAt || nearest == null)) {
                        nearestAt = last + name.length();
                        nearest = name;
                    }
                }
                inOwnSection = own.equals(nearest);
            }
            if (quoted && !inOwnSection) { // 문구가 원문에 없는 경우는 위 검사에서 이미 걸린다
                problems.add("근거 문구가 다른 계층의 절에 있음 (" + rank.segment() + " " + rank.rankNo() + "순위)");
            }
        }
        return problems;
    }

    // 계층이 다른 두 줄이 같은 근거 문구를 쓰는데 그 문구가 원문에 한 번만 나오면, 한쪽은 다른 계층의 순위를 가져다 쓴 것.
    // (순위 없이 추첨만 하는 계층에 옆 계층의 1순위가 붙은 답이 있었다.) "1·2순위에 해당하지 않는 자" 같은 REST는 계층마다 같아서 뺀다
    private static List<String> checkBorrowedQuotes(List<NoticeRankExtraction.Rank> ranks, String compactSource) {
        List<String> problems = new ArrayList<>();
        Map<String, String> segmentByQuote = new HashMap<>();
        for (NoticeRankExtraction.Rank rank : ranks) {
            String quote = NoticeExtractService.compact(rank.quote());
            if (quote.isEmpty() || rank.segment() == null || "REST".equals(rank.kind())) {
                continue;
            }
            String segment = rank.segment().strip();
            String other = segmentByQuote.putIfAbsent(quote, segment);
            int first = compactSource.indexOf(quote);
            if (other != null && !other.equals(segment) && first >= 0 && compactSource.indexOf(quote, first + 1) < 0) {
                problems.add("한 번만 나오는 근거 문구를 여러 계층에 씀 (" + other + ", " + segment + "): " + rank.quote());
            }
        }
        return problems;
    }

    // 거주 지역: 시·도로 시작해야 회원 거주지와 비교할 수 있고, 시·군·구 이름은 공고문에 실제로 있어야 한다
    private static List<String> checkRegions(NoticeRankExtraction.Rank rank, String compactSource, String where) {
        List<String> problems = new ArrayList<>();
        List<String> regions = rank.regions() == null ? List.of() : rank.regions();
        if (regions.isEmpty()) {
            problems.add("거주 지역 이름이 빔 " + where);
        }
        if (String.join(", ", regions).length() > REGIONS_LENGTH) {
            problems.add("거주 지역 목록이 " + REGIONS_LENGTH + "자를 넘음 " + where);
        }
        for (String region : regions) {
            if (region == null || region.contains(",")
                    || !(ResidenceRegionMatcher.startsWithSido(region) || startsWithNewSido(region, compactSource))) {
                problems.add("시·도로 시작하지 않는 지역 이름 " + where + ": " + region);
                continue;
            }
            String[] words = region.strip().split("\\s+");
            String last = NoticeExtractService.compact(words[words.length - 1]);
            String sido = ResidenceRegionMatcher.sidoOf(words[0]);
            // 시·군·구 이름은 온전한 이름으로 적혀 있어야 한다("서구"를 "달서구"에서 찾지 않는다). 표에 없는 새 이름은 글자만 본다
            boolean found = words.length > 1
                    ? (SigunguTable.knows(last) ? SigunguTable.appearsIn(compactSource, last) : compactSource.contains(last))
                    // 시·도만 적은 지역: 그 시·도가 어떤 이름으로든(서울, 서울시, 서울특별시) 공고문에 있어야 한다
                    : sido == null || ResidenceRegionMatcher.namesOf(sido).stream().anyMatch(compactSource::contains);
            if (!found) {
                problems.add("공고문에 없는 지역 이름 " + where + ": " + region);
            }
            // 공고문은 시·군 이름만 적어서 모델이 시·도를 잘못 붙일 수 있다(대구로 편입된 군위군을 경상북도로 적는 식)
            if (sido != null && words.length > 1 && SigunguTable.knows(words[1]) && !SigunguTable.has(sido, words[1])) {
                problems.add("시·도와 시·군·구가 맞지 않는 지역 이름 " + where + ": " + region);
            }
        }
        return problems;
    }

    // 시·도 목록에 없는 이름(새로 생긴 통합 시·도 등)이라도 시·도 모양이고 공고문에 그 이름이 있으면 저장한다.
    // 이런 지역은 회원 거주지와 비교하지 못해서 내 순위가 '확인 필요'로 나오지만, 순위 기준은 그대로 보여 줄 수 있다
    private static final List<String> SIDO_ENDINGS = List.of("특별시", "광역시", "자치시", "도");

    private static boolean startsWithNewSido(String region, String compactSource) {
        String[] words = region.strip().split("\\s+");
        return words.length > 1
                && SIDO_ENDINGS.stream().anyMatch(words[0]::endsWith)
                && compactSource.contains(NoticeExtractService.compact(words[0]));
    }

    private static boolean validArea(BigDecimal area) {
        return area != null && area.signum() >= 0 && area.compareTo(BigDecimal.valueOf(1000)) < 0;
    }

    private static boolean positive(BigDecimal area) {
        return area != null && area.signum() > 0;
    }

    // 검사를 통과한 답을 저장할 줄로 바꿈. 0으로 받은 칸은 "없음"이라 null로 저장한다
    static List<RankRule> toRules(NoticeRankExtraction extraction) {
        if ("FIRST_COME".equals(extraction.selection())) {
            return List.of(marker("FIRST_COME", FIRST_COME_TEXT,
                    extraction.selectionQuote(), extraction.selectionQuotePage()));
        }
        if ("NOT_STATED".equals(extraction.selection())) {
            return List.of(marker("NOT_STATED", "공고문에 선정 순위 기준이 적혀 있지 않습니다.", null, null));
        }
        List<RankRule> rules = new ArrayList<>();
        for (NoticeRankExtraction.Rank rank : extraction.ranks()) {
            boolean residence = "RESIDENCE".equals(rank.kind()) || "PLACE".equals(rank.kind());
            boolean subscription = "SUBSCRIPTION".equals(rank.kind());
            rules.add(new RankRule(
                    NoticeRankSchema.ALL_COMPLEXES.equals(rank.complex()) ? null : rank.complex(),
                    NoticeRankSchema.ALL_SEGMENTS.equals(rank.segment().strip()) ? null : rank.segment().strip(),
                    positive(rank.areaFrom()) ? rank.areaFrom() : null,
                    positive(rank.areaBelow()) ? rank.areaBelow() : null,
                    rank.rankNo(), rank.kind(),
                    residence ? rank.regions().stream().map(String::strip).reduce((a, b) -> a + ", " + b).orElse(null) : null,
                    subscription ? rank.minCount() : null,
                    NoticeExtractService.cut(rank.text(), TEXT_LENGTH),
                    rank.quote(), positivePage(rank.quotePage())));
        }
        if (extraction.priorNote() != null && !extraction.priorNote().isBlank()) {
            rules.add(marker(NoticeRankSchema.PRIOR, NoticeExtractService.cut(extraction.priorNote().strip(), TEXT_LENGTH),
                    extraction.priorQuote(), null));
        }
        return rules;
    }

    // pdf를 여러 개 읽은 공고는 근거 쪽수를 비운다. 쪽수만으로는 어느 공고문의 쪽인지 알 수 없다
    static List<RankRule> withoutPages(List<RankRule> rules) {
        return rules.stream()
                .map(rule -> new RankRule(rule.complexName(), rule.segment(), rule.areaFrom(), rule.areaBelow(),
                        rule.rankNo(), rule.kind(), rule.regions(), rule.minCount(), rule.text(), rule.quote(), null))
                .toList();
    }

    private static RankRule marker(String kind, String text, String quote, Integer quotePage) {
        return new RankRule(null, null, null, null, null, kind, null, null, text,
                quote == null || quote.isBlank() ? null : quote, positivePage(quotePage));
    }

    private static Integer positivePage(Integer page) {
        return page == null || page < 1 || page > Short.MAX_VALUE ? null : page; // quote_page는 SMALLINT
    }

    // 실행마다 통과 여부와 실패 이유를 한 줄씩 남김 (조건 추출과 같은 runs.log)
    private void keepRunLog(long noticeId, String stage, String model, String line) {
        try {
            Path directory = Path.of(privateDirectory, "extract-json").toAbsolutePath().normalize();
            Files.createDirectories(directory);
            Files.writeString(directory.resolve("runs.log"),
                    LocalDateTime.now().withNano(0) + " 공고 " + noticeId + " " + stage + " " + model
                            + " " + line + System.lineSeparator(),
                    StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception e) { // 기록을 못 남겨도 추출은 계속함
            log.warn("공고 {} {} 실행 기록 저장 실패: {}", noticeId, stage, e.getClass().getSimpleName());
        }
    }

    // 모델 답 원본을 파일로 남김. 저장 규칙을 바꿔도 API를 다시 부르지 않고 다시 처리할 수 있게
    private void keepAnswer(long noticeId, String stage, String rawJson) {
        try {
            Path directory = Path.of(privateDirectory, "extract-json").toAbsolutePath().normalize();
            Files.createDirectories(directory);
            Files.writeString(directory.resolve("notice-" + noticeId + "-" + stage + ".json"),
                    rawJson, StandardCharsets.UTF_8);
        } catch (Exception e) { // 파일을 못 남겨도 추출은 계속함
            log.warn("공고 {} {} 답 원본 저장 실패: {}", noticeId, stage, e.getClass().getSimpleName());
        }
    }
}
