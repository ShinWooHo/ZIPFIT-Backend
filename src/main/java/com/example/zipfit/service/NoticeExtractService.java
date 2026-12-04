package com.example.zipfit.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.stream.Collectors;

import com.example.zipfit.repository.IncomeStandardRepository;
import com.example.zipfit.repository.NoticeExtractRepository;
import com.example.zipfit.client.NoticeExtractClient;
import com.example.zipfit.constant.NoticeExtractStatus;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Service
@RequiredArgsConstructor
public class NoticeExtractService { // 공고문 pdf에서 자격 조건 추출
    static final int SEGMENT_LENGTH = 50; // eligibility_rule.segment 칸 길이
    private final NoticePdfTextExtractor textExtractor; // 글자 수 확인용
    private final NoticeExtractClient client; // 클로드 호출
    private final JsonMapper jsonMapper; // json 글자 자바객체로 변환
    private final NoticeExtractRepository repository; // 추출 기록·규칙 저장
    private final IncomeStandardRepository incomeStandardRepository; // 소득 기준표

    // 추출 결과 및 토큰 사용량
    public record ExtractResult(NoticeExtraction extraction, List<NoticePdfTextExtractor.PageText> pages,
                                int inputTokens, int outputTokens, String rawJson){}

    // 저장 결과: 통과 여부와, 통과하지 못한 이유, 소득 줄 요약(비고용)
    // applyMethod는 저장한 신청 방법 글자, 공고문에 없거나 근거 문구를 못 찾았으면 null
    public record SaveResult(boolean passed, List<String> notFound, List<String> problems, String incomeSummary,
                             String applyMethod) {}

    // 신청 방법 코드 -> 화면에 보여 줄 이름. 저장할 때 이 순서로 이어 붙임
    private static final Map<String, String> APPLY_METHOD_NAMES = applyMethodNames();

    private static Map<String, String> applyMethodNames() {
        Map<String, String> names = new LinkedHashMap<>();
        names.put("ONLINE", "인터넷");
        names.put("MOBILE", "모바일");
        names.put("VISIT", "방문");
        names.put("MAIL", "우편");
        return names;
    }

    // 모델이 고른 신청 방법을 "인터넷, 모바일"처럼 저장할 글자로 바꿈
    // 근거 문구가 원문에 없으면 믿을 수 없어서 null (저장하지 않음). 조건이 아니라 안내 정보라 통과 여부에는 넣지 않음
    static String applyMethodText(NoticeExtraction extraction, String compactSource) {
        List<String> methods = orEmpty(extraction.applyMethods());
        if (methods.isEmpty() || !isQuoted(extraction.applyMethodQuote(), compactSource)) {
            return null;
        }
        String text = APPLY_METHOD_NAMES.entrySet().stream()
                .filter(e -> methods.contains(e.getKey()))
                .map(Map.Entry::getValue)
                .collect(Collectors.joining(", "));
        return text.isEmpty() ? null : text;
    }

    // 저장 전에 정리한 결과: 계층 번호를 이름으로 바꾼 조건 줄, 금액으로 펼친 소득 줄, 걸린 문제
    record Prepared(List<NoticeExtraction.Rule> rules, List<IncomeRuleExpander.Row> incomeRows,
                    List<String> notFound, List<String> problems) {
        boolean passed() { // 줄이 1개 이상이고, 모든 근거 문구가 원문에 있고, 규칙 검사도 통과해야 통과
            return !(rules.isEmpty() && incomeRows.isEmpty()) && notFound.isEmpty() && problems.isEmpty();
        }
    }

    // pdf 1건을 한 모델로 추출, 글자를 못 읽는 pdf면 null
    public ExtractResult extractOnce(String model, Path pdf) throws IOException{
        return extractOnce(model, pdf, false);
    }

    public ExtractResult extractOnce(String model, Path pdf, boolean includeShDetails) throws IOException {
        List<NoticePdfTextExtractor.PageText> pages = textExtractor.extract(pdf);
        if(textExtractor.isUnreadable(pages)) {
            return null; // 이미지pdf는 보내지 않고 확인 필요로 넘김
        }

        String prompt = NoticeExtractPrompt.PROMPT;
        if (includeShDetails) {
            prompt += """

                    SH 상세정보도 추출한다. schedules에는 실제 청약 접수 기간만 넣는다.
                    순위·공급대상·신청 방식별 일정이 다르면 각각 추출한다.
                    start/end는 시간이 있으면 YYYY-MM-DDTHH:mm, 날짜만 있으면 YYYY-MM-DD, 값이 없으면 빈 문자열이다.
                    발표·서류제출·계약 일정은 제외한다.
                    supplies에는 단지와 주택형의 조합마다 한 행을 넣고 전체 합계 행은 제외한다.
                    같은 단지·주택형의 총 공급 수가 명시되면 그 값을 쓰고, 모르면 -1로 둔다.
                    단지명·주소·주택형은 PDF에 나오는 값만 쓰며 모르면 빈 문자열로 둔다.
                    각 행의 quote에는 원문 표 행 또는 근거 문구, quotePage에는 실제 PDF 쪽 번호를 적는다.
                    해당 정보가 없으면 빈 배열로 응답한다.
                    """;
        }
        NoticeExtractClient.ExtractAnswer answer = client.send(
                model, pdf, prompt, NoticeExtractSchema.schema(includeShDetails));

        NoticeExtraction extraction = jsonMapper.readValue(answer.text(), NoticeExtraction.class);

        return new ExtractResult(extraction, pages, answer.inputTokens(), answer.outputTokens(), answer.text());
    }

    // "가. 수급자, 나. 국가유공자"처럼 붙어 온 계층을 하나씩 나눔, 공통 조건이면 null 하나
    static List<String> splitSegments(String segment) {
        if (segment == null || segment.isBlank()) {
            return Collections.singletonList(null);
        }
        return Arrays.stream(segment.split(","))
                .map(String::strip)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    // 계층 번호(S1) -> 계층 이름. 이름의 쉼표는 계층 구분자와 겹쳐서 가운뎃점으로 바꿈
    static Map<String, String> segmentNames(List<NoticeExtraction.Segment> segments, List<String> problems) {
        Map<String, String> names = new LinkedHashMap<>();
        Set<String> used = new LinkedHashSet<>();
        for (NoticeExtraction.Segment segment : orEmpty(segments)) {
            if (segment.id() == null || segment.name() == null || segment.name().isBlank()) {
                problems.add("계층 번호나 이름이 빔: " + segment);
                continue;
            }
            String name = cut(segment.name().strip().replace(",", "·"), SEGMENT_LENGTH);
            if (!used.add(name) || names.putIfAbsent(segment.id().strip(), name) != null) {
                problems.add("계층 번호나 이름이 겹침: " + segment.id() + " " + name);
            }
        }
        return names;
    }

    // "S1,S3" -> "청년,고령자". 목록에 없는 번호는 문제로 남기고 그대로 둠
    static String resolveSegment(String ids, Map<String, String> names, List<String> problems) {
        List<String> resolved = new ArrayList<>();
        for (String id : splitSegments(ids)) {
            if (id == null) {
                return null; // 공통 조건
            }
            String name = names.get(id);
            if (name == null && names.containsValue(id)) {
                name = id; // 번호 대신 이름을 그대로 적은 경우
            }
            if (name == null) {
                problems.add("계층 목록에 없는 번호: " + id);
                name = id;
            }
            resolved.add(name);
        }
        return String.join(",", resolved);
    }

    // 모델 답을 저장할 줄로 정리하고 검증함 (DB는 건드리지 않음)
    static Prepared prepare(NoticeExtraction extraction, String source, IncomeBaseTable incomeTable) {
        List<String> problems = new ArrayList<>();
        Map<String, String> names = segmentNames(extraction.segments(), problems);

        List<NoticeExtraction.Rule> rules = NoticeRuleChecker.dedupe(orEmpty(extraction.rules()).stream()
                .map(r -> new NoticeExtraction.Rule(r.fieldCode(), resolveSegment(r.segment(), names, problems),
                        r.rankNo(), r.householdSize(), r.childTier(), r.incomeBasis(), r.valueState(),
                        r.number(), r.unit(), r.text(), r.quote(), r.quotePage()))
                .toList()); // 똑같은 줄은 한 번만 저장
        rules = addChildCount(rules);
        rules = childAgeToBirthDate(rules, toNoticeDate(extraction.noticeDate()));
        rules = rankOnlyToInfo(rules);

        List<NoticeExtraction.IncomeRule> incomeRules = orEmpty(extraction.incomeRules()).stream()
                .map(r -> new NoticeExtraction.IncomeRule(resolveSegment(r.segment(), names, problems),
                        r.rankNo(), r.valueState(), r.incomeBasis(), r.baseYear(), r.basePercent(),
                        r.householdGain1(), r.householdGain2(), r.childGain1(), r.childGain2(),
                        r.dualIncomeBasePercent(), r.fixedHouseholdSize(), r.note(), r.quote(), r.quotePage()))
                .toList();
        List<IncomeRuleExpander.Row> incomeRows = new ArrayList<>();
        for (NoticeExtraction.IncomeRule incomeRule : incomeRules) {
            incomeRule = dropNotStatedIncome(incomeRule, rules);
            if (incomeRule == null) {
                continue; // 소득 기준 문구가 없고 신분 자격 줄이 따로 있는 계층은 소득 줄을 만들지 않음
            }
            IncomeRuleExpander.Result expanded = IncomeRuleExpander.expand(incomeRule, source, incomeTable);
            incomeRows.addAll(expanded.rows());
            problems.addAll(expanded.problems());
        }

        Set<String> quotes = new LinkedHashSet<>();
        rules.forEach(r -> quotes.add(r.quote()));
        incomeRules.forEach(r -> quotes.add(r.quote()));
        List<String> notFound = new ArrayList<>(); // 원문에서 못 찾은 근거 문구
        for (String quote : quotes) {
            if (!isQuoted(quote, source)) {
                notFound.add(String.valueOf(quote));
            }
        }

        problems.addAll(NoticeRuleChecker.check(rules)); // 문구는 맞아도 판정에 쓰면 틀리는 줄
        problems.addAll(NoticeRuleChecker.checkIncome(orEmpty(extraction.segments()), names, incomeRules));
        problems.addAll(NoticeRuleChecker.checkChildTiers(rules, incomeRules));
        problems.addAll(NoticeRuleChecker.checkConflictingChoices(rules));
        problems.addAll(NoticeRuleChecker.checkLimitAmounts(rules, source));
        problems.addAll(NoticeRuleChecker.checkRegions(rules));
        return new Prepared(rules, incomeRows, notFound, problems);
    }

    // 소득 기준 문구가 없는 계층(NOT_STATED)의 소득 규칙을 정리함.
    // 그 계층에 수급자·한부모 같은 신분 자격 줄(OTHER)이 있으면 소득 줄을 만들지 않음:
    // 신분 자격 줄이 이미 '확인 필요'로 남고, 없는 소득 한도를 "월소득 상한 확인 필요"로 보여 주면 틀린 안내가 됨 (5642)
    // 신분 자격 줄이 없는 계층(순위가 다른 줄만 있는 경우 포함)과 공통 조건은 전처럼 확인 필요 한 줄로 남김
    // 돌려주는 값: 그대로 쓸 규칙, 남길 계층만 담은 규칙, 남길 계층이 없으면 null
    static NoticeExtraction.IncomeRule dropNotStatedIncome(NoticeExtraction.IncomeRule incomeRule,
                                                           List<NoticeExtraction.Rule> rules) {
        if (!"NOT_STATED".equals(incomeRule.valueState())) {
            return incomeRule;
        }
        Set<String> withStatusRule = new LinkedHashSet<>(); // 신분 자격 줄이 있는 계층
        for (NoticeExtraction.Rule rule : rules) {
            // 순위가 다른 신분 자격 줄은 이 소득 규칙의 순위를 대신 막아 주지 못함 (그 순위만 통과로 바뀔 수 있음)
            boolean sameRank = rule.rankNo() == null || rule.rankNo().equals(incomeRule.rankNo());
            if ("OTHER".equals(rule.fieldCode()) && "VALUE".equals(rule.valueState()) && sameRank) {
                for (String segment : splitSegments(rule.segment())) {
                    if (segment != null) {
                        withStatusRule.add(segment);
                    }
                }
            }
        }
        List<String> keep = new ArrayList<>();
        for (String segment : splitSegments(incomeRule.segment())) {
            if (segment == null) {
                return incomeRule; // 공통 조건은 그대로 확인 필요로 남김
            }
            if (!withStatusRule.contains(segment)) {
                keep.add(segment);
            }
        }
        if (keep.isEmpty()) {
            return null;
        }
        return new NoticeExtraction.IncomeRule(String.join(",", keep), incomeRule.rankNo(), incomeRule.valueState(),
                incomeRule.incomeBasis(), incomeRule.baseYear(), incomeRule.basePercent(),
                incomeRule.householdGain1(), incomeRule.householdGain2(), incomeRule.childGain1(),
                incomeRule.childGain2(), incomeRule.dualIncomeBasePercent(), incomeRule.fixedHouseholdSize(),
                incomeRule.note(), incomeRule.quote(), incomeRule.quotePage());
    }

    // 막내 자녀 나이 조건을 "이 날짜 이후 출생" 조건으로 바꿔 저장함. 회원에게 나이가 아니라 출생일을 받기 때문
    // (나이는 시간이 지나면 달라져서, 저장해 둔 답을 다음 공고에 다시 쓸 수 없음. 태아는 출산 예정일로 답함)
    // N세 이하: 기준일에 아직 만 N+1세가 되지 않은 자녀 → (기준일 - (N+1)년)의 다음 날 이후 출생
    // N년 이내 출산: (기준일 - N년) 이후 출생
    // 기준일은 모집공고일로 봄. 공고가 신청일 기준으로 적은 경우 그 사이 날짜만큼 차이가 날 수 있음
    // 모집공고일이나 나이를 알 수 없으면 날짜를 만들 수 없어 기타 조건으로 남김(판정에서 확인 필요)
    static List<NoticeExtraction.Rule> childAgeToBirthDate(List<NoticeExtraction.Rule> rules, LocalDateTime noticeDate) {
        return rules.stream().map(rule -> {
            if (!"YOUNGEST_CHILD_AGE_MAX".equals(rule.fieldCode()) || !"VALUE".equals(rule.valueState())) {
                return rule;
            }
            boolean years = rule.unit() != null && rule.unit().strip().equals("년");
            BigDecimal number = rule.number();
            boolean whole = number != null && number.signum() >= 0 && number.stripTrailingZeros().scale() <= 0
                    && number.compareTo(BigDecimal.valueOf(150)) <= 0;
            if (noticeDate == null || !whole) {
                String limit = number == null ? "" : number.stripTrailingZeros().toPlainString();
                return new NoticeExtraction.Rule("OTHER", rule.segment(), rule.rankNo(), null, null, null, "VALUE",
                        number, rule.unit(), "막내 자녀 " + limit + (years ? "년 이내 출생" : "세 이하"),
                        rule.quote(), rule.quotePage());
            }
            int n = number.intValueExact();
            LocalDate base = noticeDate.toLocalDate();
            LocalDate from = years ? base.minusYears(n) : base.minusYears(n + 1L).plusDays(1);
            return new NoticeExtraction.Rule("YOUNGEST_CHILD_BIRTH_DATE_MIN", rule.segment(), rule.rankNo(),
                    null, null, null, "VALUE", null, null, from.toString(), rule.quote(), rule.quotePage());
        }).toList();
    }

    // 순위를 가르는 거주 지역·청약통장 납입 횟수는 신청 자격이 아니라 당첨 우선순위임
    // (1순위 해당 지역 거주, 2순위 연접 지역, 그 밖은 다음 순위처럼 순위 밖이어도 신청은 할 수 있음)
    // 판정은 어느 순위도 충족하지 못하면 신청 불가로 보므로, 이런 줄은 비교 조건이 아니라 참고 사항(INFO)으로 저장함
    private static final Set<String> RANK_ONLY_FIELDS = Set.of("RESIDENCE_REGION_EQ", "SUBSCRIPTION_PAYMENT_COUNT_MIN");

    static List<NoticeExtraction.Rule> rankOnlyToInfo(List<NoticeExtraction.Rule> rules) {
        return rules.stream().map(rule -> {
            if (rule.rankNo() == null || !RANK_ONLY_FIELDS.contains(rule.fieldCode())
                    || !"VALUE".equals(rule.valueState())) {
                return rule;
            }
            String text = "RESIDENCE_REGION_EQ".equals(rule.fieldCode())
                    ? rule.text() + " 거주"
                    : "청약통장 " + (rule.number() == null ? "" : rule.number().stripTrailingZeros().toPlainString())
                            + "회 이상 납입";
            // 순위 칸은 비워서 순위 묶음의 충족 여부에 끼지 않게 하고, 몇 순위 기준인지는 글자로 남김
            return new NoticeExtraction.Rule("INFO", rule.segment(), null, null, null, null, "VALUE",
                    null, null, rule.rankNo() + "순위: " + text, rule.quote(), rule.quotePage());
        }).toList();
    }

    // 자녀 나이 조건만 있고 자녀 수 조건이 없으면 "자녀 1명 이상" 줄을 같이 저장함
    // 자녀가 없는 사람은 나이 질문에 답할 수 없어서, 자녀 수 0명으로 불충족을 가릴 수 있게 하려고
    static List<NoticeExtraction.Rule> addChildCount(List<NoticeExtraction.Rule> rules) {
        List<NoticeExtraction.Rule> result = new ArrayList<>(rules);
        for (NoticeExtraction.Rule rule : rules) {
            if (!"YOUNGEST_CHILD_AGE_MAX".equals(rule.fieldCode()) || !"VALUE".equals(rule.valueState())) {
                continue;
            }
            boolean hasCount = result.stream().anyMatch(r -> "MINOR_CHILD_COUNT_MIN".equals(r.fieldCode())
                    && java.util.Objects.equals(r.segment(), rule.segment())
                    && java.util.Objects.equals(r.rankNo(), rule.rankNo()));
            if (!hasCount) {
                result.add(new NoticeExtraction.Rule("MINOR_CHILD_COUNT_MIN", rule.segment(), rule.rankNo(),
                        null, null, null, "VALUE", BigDecimal.ONE, "명", null, rule.quote(), rule.quotePage()));
            }
        }
        return result;
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }

    // DB 칸 길이를 넘는 글자는 잘라서 저장이 통째로 실패하지 않게 함
    static String cut(String text, int length) {
        return text == null || text.length() <= length ? text : text.substring(0, length);
    }

    // 금액 단위면 원으로 바꾸고, %·세·년 같은 단위는 숫자 그대로
    static BigDecimal toValueNum(BigDecimal number, String unit) {
        if (number == null) return null;
        if (unit != null && unit.strip().endsWith("원")) {
            return NoticeAmountConverter.toWon(number, unit);
        }
        return number;
    }

    // 저장할 숫자 값. 혼인 기간 조건은 개월로 비교하므로 공고문이 "10년"처럼 년으로 적었으면 개월로 바꿈
    static BigDecimal toValueNum(NoticeExtraction.Rule rule) {
        BigDecimal value = toValueNum(rule.number(), rule.unit());
        boolean years = rule.unit() != null && rule.unit().strip().equals("년");
        if (value != null && years && "MARRIAGE_DURATION_MONTHS_MAX".equals(rule.fieldCode())) {
            return value.multiply(BigDecimal.valueOf(12));
        }
        return value;
    }

    // "2026-03-15" 글자를 날짜로 바꿈, 없거나 형식이 틀리면 null
    static LocalDateTime toNoticeDate(String noticeDate) {
        if (noticeDate == null || noticeDate.isBlank()) return null;
        try {
            return LocalDate.parse(noticeDate.strip()).atStartOfDay();
        } catch (DateTimeParseException e) {
            return null; // 모델이 "2026.03.15"처럼 다른 형식으로 줄 수 있음
        }
    }

    // 글자 모양을 통일하고 공백·줄바꿈을 전부 지움, pdf는 단어 사이 공백이 깨져서
    static String compact(String text) {
        if (text == null) return "";
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC); // 전각 괄호·호환 문자를 보통 글자로
        return normalized.replaceAll("[\\s\\p{Z}\\u200B-\\u200D\\uFEFF]+", "") // 일반 공백 + NBSP 같은 특수 공백 + 폭 없는 문자
                .replaceAll("[\\u2018-\\u201F'\"`\\u00B4\\u2032\\u2033]", "") // 따옴표는 모양이 여러 가지라 비교에서 뺌 (공고문은 ‘ ’, 모델은 ' ')
                .replaceAll("[\\u318D\\u2027\\u2219\\u30FB\\u2022\\u119E]", "·") // 가운뎃점 모양 통일
                .replaceAll("[\\u2010-\\u2015\\u2212]", "-") // 줄표 모양 통일
                .replaceAll("[\\u223C\\u301C]", "~"); // 물결표 모양 통일
    }

    // 한글·영문·숫자·흔한 기호가 아닌 글자를 코드값으로, 불일치 원인 찾기용
    static String oddChars(String text) {
        if (text == null) return "";
        return text.codePoints()
                .filter(c -> !(c >= 0xAC00 && c <= 0xD7A3) && !(c >= 0x21 && c <= 0x7E) && c != ' ')
                .distinct()
                .mapToObj(c -> String.format("U+%04X", c))
                .collect(Collectors.joining(" "));
    }

    // 근거 문구가 원문에 그대로 있는지
    static boolean isQuoted(String quote, String compactSource) {
        String q = compact(quote);
        return !q.isEmpty() && compactSource.contains(q);
    }

    // 추출 결과를 실행 기록과 규칙 줄로 저장하고, 검증 통과 여부를 돌려줌
    @Transactional
    public SaveResult save(long noticeId, String model, String stage, ExtractResult result) {
        var shDetails = result.extraction().shDetails();
        if (shDetails != null && !repository.lockShNoticeForExtraction(noticeId)) {
            return new SaveResult(true, List.of(), List.of(), null, null);
        }
        repository.deleteRules(noticeId); // 같은 공고를 다시 돌려도 규칙이 쌓이지 않게

        String source = compact(result.pages().stream()
                .map(NoticePdfTextExtractor.PageText::text)
                .reduce("", String::concat)); // 원문 전체를 공백 없이 한 덩어리로

        // 소득 기준표는 DB에서 읽는다. 표에 줄을 추가하면 다음 추출부터 바로 쓰임
        IncomeBaseTable incomeTable = new IncomeBaseTable(incomeStandardRepository.findAll());
        Prepared prepared = prepare(result.extraction(), source, incomeTable);
        if (!prepared.notFound().isEmpty()) {
            log.warn("근거 문구 불일치 noticeId={} model={} {}건: {}",
                    noticeId, model, prepared.notFound().size(), prepared.notFound()); // 왜 FAIL인지 보려고
            prepared.notFound().forEach(quote -> log.warn("불일치 문구 특수 글자: {} | {}", oddChars(quote), quote));
        }
        if (!prepared.problems().isEmpty()) {
            log.warn("규칙 검사 실패 noticeId={} model={} {}건: {}",
                    noticeId, model, prepared.problems().size(), prepared.problems());
        }
        Set<String> registeredCodes = repository.findRuleFieldCodes();
        Set<String> missingCodes = new LinkedHashSet<>();
        for (NoticeExtraction.Rule rule : prepared.rules()) {
            if (!registeredCodes.contains(rule.fieldCode())) missingCodes.add(rule.fieldCode());
        }
        for (IncomeRuleExpander.Row row : prepared.incomeRows()) {
            if (!registeredCodes.contains(row.rule().fieldCode())) missingCodes.add(row.rule().fieldCode());
        }
        List<String> problems = new ArrayList<>(prepared.problems());
        if (!missingCodes.isEmpty()) {
            problems.add("rule_field에 등록되지 않은 조건 코드: " + missingCodes);
            log.warn("등록되지 않은 추출 조건 코드 noticeId={} codes={}", noticeId, missingCodes);
        }
        boolean passed = prepared.passed() && missingCodes.isEmpty();

        // 저장에 성공한 추출 결과도 자동 검증에 실패하면 검수에 필요한 사유를 실행 기록에 남긴다.
        List<String> failureReasons = new ArrayList<>();
        if (prepared.rules().isEmpty() && prepared.incomeRows().isEmpty()) {
            failureReasons.add("저장할 자격 조건이 없습니다.");
        }
        if (!prepared.notFound().isEmpty()) {
            failureReasons.add("PDF 원문에서 확인되지 않은 인용구 " + prepared.notFound().size() + "건");
        }
        failureReasons.addAll(problems);
        long runId = repository.insertRun(noticeId, model, stage, passed ? "PASS" : "FAIL",
                result.inputTokens(), result.outputTokens(),
                passed ? null : String.join("\n", failureReasons));
        for (NoticeExtraction.Rule rule : prepared.rules()) {
            if (registeredCodes.contains(rule.fieldCode())) {
                insertRows(noticeId, runId, rule, null, isQuoted(rule.quote(), source));
            }
        }
        for (IncomeRuleExpander.Row row : prepared.incomeRows()) {
            // 계산 금액을 공고문에서 못 찾은 줄은 미검증으로 저장해 판정에서 확인 필요가 되게 함
            if (registeredCodes.contains(row.rule().fieldCode())) {
                insertRows(noticeId, runId, row.rule(), row.addonKind(),
                        row.amountOk() && isQuoted(row.rule().quote(), source));
            }
        }

        boolean shNotice = repository.isShNotice(noticeId);
        // SH 접수 일정과 공급 정보는 승인 시 반영할 검수용 초안으로 저장한다.
        if (shNotice && shDetails != null) {
            repository.saveShDetailsDraft(noticeId, jsonMapper.writeValueAsString(shDetails));
        }
        NoticeExtractStatus status = statusAfterSave(passed, shNotice);
        String applyMethod = applyMethodText(result.extraction(), source);
        repository.updateNotice(noticeId,
                toNoticeDate(result.extraction().noticeDate()),
                applyMethod,
                status.name()); // 통과면 판정에 사용, 아니면 관리자 확인

        return new SaveResult(passed, prepared.notFound(), problems, incomeSummary(prepared.incomeRows()),
                applyMethod);
    }

    // 추출 뒤 공고 상태: 검증 통과면 공개(APPROVED), 실패면 검수 필요. SH는 통과해도 검수 필요
    static NoticeExtractStatus statusAfterSave(boolean passed, boolean shNotice) {
        return passed && !shNotice ? NoticeExtractStatus.APPROVED : NoticeExtractStatus.REVIEW_REQUIRED;
    }


    // 소득 줄이 어떻게 저장됐는지 한 줄로: 기준 없음 / 금액 줄(확인·미확인) / 확인 필요
    static String incomeSummary(List<IncomeRuleExpander.Row> rows) {
        long none = rows.stream().filter(r -> "NONE".equals(r.rule().valueState())).count();
        long review = rows.stream().filter(r -> "NEEDS_REVIEW".equals(r.rule().valueState())).count();
        long amounts = rows.stream().filter(r -> "VALUE".equals(r.rule().valueState())).count();
        long checked = rows.stream().filter(r -> "VALUE".equals(r.rule().valueState()) && r.amountOk()).count();
        return "기준 없음 " + none + "줄, 금액 " + amounts + "줄(공고문 확인 " + checked + "줄), 확인 필요 " + review + "줄";
    }

    // 계층마다 한 줄씩 저장
    private void insertRows(long noticeId, long runId, NoticeExtraction.Rule rule, String addonKind, boolean verified) {
        BigDecimal valueNum = toValueNum(rule);
        for (String segment : splitSegments(rule.segment())) {
            repository.insertRule(noticeId, runId, rule, segment, valueNum, addonKind, verified);
        }
    }
}
