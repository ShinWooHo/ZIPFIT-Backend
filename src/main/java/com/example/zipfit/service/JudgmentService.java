package com.example.zipfit.service;

import com.example.zipfit.constant.NoticeExtractStatus;
import com.example.zipfit.constant.JudgmentStatus;
import com.example.zipfit.domain.UserProfile;
import com.example.zipfit.dto.input.ExtraQuestionResponse;
import com.example.zipfit.dto.judgment.FinalJudgmentResponse;
import com.example.zipfit.dto.judgment.FinalJudgmentResponse.Condition;
import com.example.zipfit.dto.judgment.FinalJudgmentResponse.ReviewReason;
import com.example.zipfit.dto.judgment.JudgmentSummary;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.JudgmentRepository;
import com.example.zipfit.repository.JudgmentRepository.Rule;
import com.example.zipfit.repository.UserProfileRepository;
import com.example.zipfit.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import static com.example.zipfit.constant.JudgmentStatus.*;

@Service
@RequiredArgsConstructor
public class JudgmentService {
    private final JudgmentRepository judgmentRepository;
    private final UserProfileRepository profileRepository;
    private final UserRepository userRepository;
    private final ExtraQuestionService extraQuestionService;

    // 기본 정보와 공고 조건을 한 트랜잭션에서 읽고, 매 요청마다 목록을 다시 판정한다.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<JudgmentSummary> findAll(long userId) {
        // 토큰에서 받은 회원 번호로 users를 조회한다. User에 가입 시 저장한 혼인 여부와 혼인일이 있다.
        var user = userRepository.findById(userId)
                // 회원이 삭제되어 조회 결과가 없으면 인증 오류를 반환한다.
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));

        // 같은 회원 번호로 user_profile을 조회한다. 미등록 상태는 null로 넘겨 조건별로 처리한다.
        UserProfile profile = profileRepository.findById(userId).orElse(null);
        // 판정할 공고와 각 공고의 모집공고일·검증 상태를 가져온다.
        var notices = judgmentRepository.findNotices();
        if (notices.isEmpty()) {
            // 판정할 공고가 없으면 빈 목록으로 응답한다.
            return List.of();
        }

        // 공고마다 별도 쿼리를 실행하지 않도록 규칙을 한 번에 읽고 공고 번호로 묶는다.
        var rulesByNotice = judgmentRepository.findRules().stream().collect(Collectors.groupingBy(Rule::noticeId));

        // 공고 한 건마다 규칙을 평가하고 응답 항목 한 건으로 변환한다.
        return notices.stream().map(notice -> {
            // 현재 공고의 규칙만 꺼내고, 기준 없음은 빼고 가구원 수별 줄은 내 가구원 수 줄로 고른다.
            var rules = BasicJudgment.selectRules(rulesByNotice.getOrDefault(notice.noticeId(), List.of()), profile == null ? null : profile.getHouseholdSize());
            // profile은 가입 후 기본정보, user는 가입 시 혼인 정보다. 같은 공고 판정에 둘 다 전달한다.
            var status = BasicJudgment.evaluate(notice, rules, profile, user);
            // 판정 결과를 공고 번호 및 제목과 묶어 GET /judgments 응답에 담는다.
            return new JudgmentSummary(notice.noticeId(), notice.title(), status);
        }).toList();
    }

    // 공고, 규칙, 입력값을 같은 시점에 읽어 요청마다 단건 판정을 계산한다.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public FinalJudgmentResponse judgeNotice(long userId, long noticeId, Map<String, JsonNode> submittedAnswers) {
        // 16번 응답에 실제로 평가한 조건과 원문 근거를 함께 담는다.
        return evaluateNotice(userId, noticeId, submittedAnswers, new ArrayList<>(), null);
    }

    // 최종 상태와 설명 근거가 같은 시점의 회원 정보·공고 조건을 사용하도록 함께 조회한다.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public JudgmentEvidence collectEvidence(long userId, long noticeId, Map<String, JsonNode> submittedAnswers) {
        // 17번은 16번과 같은 판정을 수행하면서 공고 조건별 평가 결과도 모은다.
        var conditions = new ArrayList<ConditionEvidence>();
        var judgment = evaluateNotice(userId, noticeId, submittedAnswers, null, conditions);
        return new JudgmentEvidence(judgment, List.copyOf(conditions));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ChatbotEvidence collectChatbotEvidence(long userId, long noticeId, Map<String, JsonNode> submittedAnswers) {
        // 17번과 같은 규칙 엔진 결과를 사용하고 미승인 공고의 조건은 모델에 제공하지 않는다.
        var evidence = collectEvidence(userId, noticeId, submittedAnswers);
        if (evidence.judgment().reviewReason() == ReviewReason.NOTICE_NOT_APPROVED) {
            return new ChatbotEvidence(evidence, List.of());
        }
        // conditions는 회원 입력과 조건을 비교한 결과이고 verifiedRules는 공고의 기준이다.
        // 입력이 부족해 판정을 확정할 수 없어도 검수된 기준 자체는 챗봇에서 설명할 수 있다.
        var verifiedRules = judgmentRepository.findRules(noticeId).stream().filter(Rule::verified).toList();
        return new ChatbotEvidence(evidence, verifiedRules);
    }

    private FinalJudgmentResponse evaluateNotice(long userId, long noticeId,
            Map<String, JsonNode> submittedAnswers, List<Condition> responseConditions, List<ConditionEvidence> conditions) {
        // 인증 회원과 주소가 가리키는 공고를 조회한다.
        var user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        var notice = judgmentRepository.findNotice(noticeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTICE_NOT_FOUND));

        // 검증된 개별 질문이 있어도 공고 전체가 미승인이면 판정 진행을 보류한다.
        if (notice.extractStatus() != NoticeExtractStatus.APPROVED) {
            return new FinalJudgmentResponse(noticeId, NEEDS_REVIEW, ReviewReason.NOTICE_NOT_APPROVED,
                    responseConditions == null ? null : List.of());
        }

        // 13번과 같은 질문 정의로 코드 및 값 형식을 검증한 뒤, 같은 공고의 규칙을 가져온다.
        var questions = extraQuestionService.findByNoticeId(noticeId);
        var answers = ExtraJudgmentAnswers.validate(questions, submittedAnswers);
        var profile = profileRepository.findById(userId).orElse(null);
        // 15번과 같은 기준으로 비교할 줄을 고른다. (기준 없음 빼기, 가구원 수별 줄 고르기)
        var rules = BasicJudgment.selectRules(judgmentRepository.findRules(noticeId),
                profile == null ? null : profile.getHouseholdSize());

        // 질문과 연결된 규칙은 제출 답변으로, 나머지는 15번의 기본정보 비교로 평가한다.
        var status = BasicJudgment.evaluate(notice, rules, rule -> {
            boolean extra = answers.hasQuestion(rule);
            var result = extra ? answers.evaluate(rule, false)
                    : BasicJudgment.evaluateRule(notice, rule, profile, user);
            var question = extra ? answers.questions().get(rule.inputCode()) : null;
            if (responseConditions != null) {
                // 사유 확인을 위한 재평가 결과는 제외하고 이 조건의 실제 판정 결과만 넣는다.
                responseConditions.add(toResponseCondition(rule, question, result));
            }
            if (conditions != null) {
                // 미입력 답변만 충족으로 가정했을 때 결과가 바뀌는 조건을 추가 답변 대상으로 표시한다.
                boolean missingAnswer = extra && result == NEEDS_REVIEW && answers.evaluate(rule, true) == ELIGIBLE;
                // 비교 결과가 확정됐거나 답변만 빠진 조건이라면 공고의 기준값을 설명에 쓸 수 있다.
                // 그 밖의 확인 필요 조건은 기준을 추정하지 않도록 기준값을 비워 둔다.
                boolean hasConfirmedCriterion = result != NEEDS_REVIEW || missingAnswer;
                conditions.add(new ConditionEvidence(rule.segment(), rule.fieldCode(), result, missingAnswer,
                        question == null ? null : question.label(), unitOf(rule, question),
                        hasConfirmedCriterion ? rule.amount() : null, hasConfirmedCriterion ? rule.text() : null));
            }
            return result;
        });
        var details = responseConditions == null ? null : List.copyOf(responseConditions);
        if (status != NEEDS_REVIEW) {
            return new FinalJudgmentResponse(noticeId, status, null, details);
        }

        // 미입력 추가 답변이 모두 조건을 충족한다고 가정한 결과로 확인 필요 사유를 구분한다.
        // 이 가정은 사유를 고를 때만 쓰고, 앞에서 계산한 실제 판정 상태는 그대로 반환한다.
        var withMissingAnswers = BasicJudgment.evaluate(notice, rules, rule -> answers.hasQuestion(rule)
                ? answers.evaluate(rule, true)
                : BasicJudgment.evaluateRule(notice, rule, profile, user));
        var reason = withMissingAnswers == ELIGIBLE ? ReviewReason.ADDITIONAL_ANSWERS_REQUIRED
                : ReviewReason.PROFILE_OR_RULES_UNAVAILABLE;
        return new FinalJudgmentResponse(noticeId, NEEDS_REVIEW, reason, details);
    }

    private static Condition toResponseCondition(Rule rule, ExtraQuestionResponse question, JudgmentStatus status) {
        // 규칙의 표시 이름과 저장된 원문 근거를 같은 조건의 평가 결과에 연결한다.
        var display = rule.display();
        String label = display == null ? null : display.label();
        if (label == null || label.isBlank()) {
            label = question == null ? rule.fieldCode() : question.label();
        }
        return new Condition(label, formatCriterion(rule, question), status,
                display == null ? null : display.quote(), display == null ? null : display.quotePage());
    }

    private static String formatCriterion(Rule rule, ExtraQuestionResponse question) {
        // 검증되지 않았거나 현재 규칙 엔진이 해석하지 못하는 복합 기준은 추정하지 않는다.
        if (!BasicJudgment.isComparable(rule)) {
            return null;
        }
        String code = rule.fieldCode();
        boolean numeric = question == null ? code.endsWith("_MIN") || code.endsWith("_MAX")
                : "NUMBER".equals(question.inputType());
        if (numeric) {
            if (rule.amount() == null) {
                return null;
            }
            // 숫자에 DB의 단위와 비교 방향을 붙인다.
            String unit = unitOf(rule, question);
            BigDecimal value = rule.amount().stripTrailingZeros();
            String amount = value.toPlainString();
            if ("원".equals(unit)) {
                var formatter = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.ROOT));
                formatter.setMaximumFractionDigits(Math.max(0, value.scale()));
                amount = formatter.format(value);
            }
            amount += unit == null ? "" : unit;
            if (code.endsWith("_MIN")) {
                return amount + " 이상";
            }
            if (code.endsWith("_MAX")) {
                return amount + " 이하";
            }
            return code.endsWith("_EQ") ? amount : null;
        }

        String text = rule.text();
        if (text == null || text.isBlank()) {
            return null;
        }
        // 날짜에는 비교 방향을 표시하고 선택형 기준에는 가능하면 선택지의 표시 문구를 쓴다.
        if (question != null && "DATE".equals(question.inputType())) {
            if (code.endsWith("_MIN")) {
                return text + " 이후";
            }
            if (code.endsWith("_MAX")) {
                return text + " 이전";
            }
        }
        if (!code.endsWith("_EQ")) {
            return null;
        }
        if (question != null && question.choiceOptions() != null) {
            return question.choiceOptions().stream().filter(option -> text.equals(option.value()))
                    .map(option -> option.label()).findFirst().orElse(text);
        }
        return text;
    }

    // 기준 숫자에 붙일 단위. 16번 조건 표시와 17·18번 설명 자료가 같은 단위를 쓰도록 한 곳에서 정한다.
    // 나이와 혼인 기간은 계산에 사용하는 단위다.
    private static String unitOf(Rule rule, ExtraQuestionResponse question) {
        String unit = switch (rule.fieldCode()) {
            case "AGE_MIN", "AGE_MAX" -> "세";
            case "MARRIAGE_DURATION_MONTHS_MAX" -> "개월";
            case "MONTHLY_INCOME_MAX", "TOTAL_ASSETS_SELF_MAX", "TOTAL_ASSETS_HOUSEHOLD_MAX",
                 "CAR_VALUE_SELF_MAX", "CAR_VALUE_HOUSEHOLD_MAX" -> "원";
            default -> rule.display() == null ? null : rule.display().unit();
        };

        if (unit == null && question != null) {
            unit = question.unit();
        }
        return unit;
    }

    public record JudgmentEvidence(FinalJudgmentResponse judgment, List<ConditionEvidence> conditions) {}

    public record ChatbotEvidence(JudgmentEvidence evaluation, List<Rule> verifiedRules) {}

    public record ConditionEvidence(String segment, String fieldCode, JudgmentStatus status,
            boolean missingAnswer, String questionLabel, String unit, BigDecimal expectedNumber, String expectedText) {}
}
