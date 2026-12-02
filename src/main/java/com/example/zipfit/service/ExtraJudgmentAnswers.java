package com.example.zipfit.service;

import com.example.zipfit.constant.JudgmentStatus;
import com.example.zipfit.dto.input.ExtraQuestionResponse;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.JudgmentRepository.Rule;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.example.zipfit.constant.JudgmentStatus.*;

// 16번이 13번의 입력 정의를 바탕으로 답변을 검증하고 공고 규칙과 비교한다.
record ExtraJudgmentAnswers(Map<String, ExtraQuestionResponse> questions, Map<String, JsonNode> answers) {
    static ExtraJudgmentAnswers validate(List<ExtraQuestionResponse> definitions, Map<String, JsonNode> submitted) {
        // 질문 코드로 정의를 찾아 다른 공고의 질문이나 기본정보 코드가 제출되는 것을 막는다.
        var questions = definitions.stream().collect(Collectors.toMap(ExtraQuestionResponse::inputCode, q -> q));
        submitted.forEach((code, value) -> {
            var question = questions.get(code);
            if (question == null || value == null || !isValid(question, value)) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }
        });
        // 생략된 질문은 최종 결과가 계산되는 단계에서 확인 필요로 평가한다.
        return new ExtraJudgmentAnswers(questions, submitted);
    }

    private static boolean isValid(ExtraQuestionResponse question, JsonNode value) {
        // 입력 타입은 클라이언트가 보낸 값이 아닌 DB의 질문 정의에서 가져온다.
        return switch (question.inputType()) {
            // 자녀 수, 납입 횟수처럼 세는 값이라 음수는 받지 않는다.
            case "NUMBER" -> value.isNumber() && value.decimalValue().signum() >= 0;
            case "DATE" -> value.isString() && isAllowedDate(readDate(value.asString()));
            case "SELECT" -> isOption(question, value);
            case "MULTI" -> isOptionList(question, value);
            // 거주 지역은 "부산광역시 수영구 광안동"처럼 시·도부터 읍·면·동까지 띄어 쓴 글자로 받는다.
            case "REGION" -> value.isString() && !value.asString().isBlank() && value.asString().length() <= 100;
            default -> false;
        };
    }

    private static boolean isOptionList(ExtraQuestionResponse question, JsonNode values) {
        // 복수 선택은 비어 있지 않은 배열이다. 각 값은 등록된 선택지이고 중복 없이 들어와야 한다.
        if (!values.isArray() || values.isEmpty()) {
            return false;
        }
        var selected = new HashSet<String>();
        for (var value : values) {
            if (!isOption(question, value) || !selected.add(value.asString())) {
                return false;
            }
        }
        return true;
    }

    private static boolean isOption(ExtraQuestionResponse question, JsonNode value) {
        // 화면용 label 대신 13번에서 내려준 선택지의 value 코드를 받는다.
        return value.isString() && hasOption(question, value.asString());
    }

    private static boolean hasOption(ExtraQuestionResponse question, String value) {
        return question.choiceOptions().stream().anyMatch(option -> option.value().equals(value));
    }

    // 추가 질문의 날짜는 자녀 출생일이다. 태아는 출산 예정일로 답하므로 1년 뒤까지는 받고,
    // 그보다 먼 미래와 1900년 이전 날짜는 잘못 넣은 값으로 보고 받지 않는다.
    private static boolean isAllowedDate(LocalDate date) {
        return date != null && !date.isBefore(LocalDate.of(1900, 1, 1)) &&
                !date.isAfter(LocalDate.now().plusYears(1));
    }

    private static LocalDate readDate(String value) {
        // 요청 날짜와 조건 날짜에 같은 ISO 날짜 형식을 적용한다.
        try {
            return value == null ? null : LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    boolean hasQuestion(Rule rule) {
        // 규칙과 질문은 rule_field에 등록된 inputCode로 연결된다.
        return rule.inputCode() != null && questions.containsKey(rule.inputCode());
    }

    JudgmentStatus evaluate(Rule rule, boolean assumeMissingAnswerMatches) {
        // 미검증 규칙이나 복합 기준은 제출한 값이 있어도 단일 값으로 확정할 수 없다.
        if (!BasicJudgment.isComparable(rule)) {
            return NEEDS_REVIEW;
        }
        var question = questions.get(rule.inputCode());
        var answer = answers.get(rule.inputCode());
        var fieldCode = rule.fieldCode();
        boolean equality = fieldCode.endsWith("_EQ");
        boolean minimum = fieldCode.endsWith("_MIN");
        boolean maximum = fieldCode.endsWith("_MAX");

        // 기준값과 비교 연산을 해석할 수 있어야 추가 답변으로 해결 가능한 규칙이다.
        var expectedDate = "DATE".equals(question.inputType()) ? readDate(rule.text()) : null;
        boolean comparable = switch (question.inputType()) {
            case "NUMBER" -> rule.amount() != null && (equality || minimum || maximum);
            case "DATE" -> expectedDate != null && (equality || minimum || maximum);
            case "SELECT", "MULTI" -> equality && hasOption(question, rule.text());
            case "REGION" -> equality && rule.text() != null && !rule.text().isBlank();
            default -> false;
        };
        if (!comparable) {
            return NEEDS_REVIEW;
        }
        // 두 번째 판정에서는 답변이 더 필요하다는 사유를 계산하기 위해 이 규칙만 충족으로 가정한다.
        if (answer == null) {
            return assumeMissingAnswerMatches ? ELIGIBLE : NEEDS_REVIEW;
        }
        // 거주 지역은 공고가 허용한 지역 목록 중 한 곳에 사는지 본다. 시·도를 알아볼 수 없으면 확인 필요다.
        if ("REGION".equals(question.inputType())) {
            return ResidenceRegionMatcher.judge(rule.text(), answer.asString());
        }

        // 숫자는 소수점을 유지한다. 복수 선택은 요구 코드가 배열에 포함돼야 충족이다.
        int comparison = switch (question.inputType()) {
            case "NUMBER" -> answer.decimalValue().compareTo(rule.amount());
            case "DATE" -> readDate(answer.asString()).compareTo(expectedDate);
            case "SELECT" -> answer.asString().compareTo(rule.text());
            case "MULTI" -> answer.valueStream().anyMatch(value -> value.asString().equals(rule.text())) ? 0 : 1;
            default -> throw new IllegalStateException("Unsupported question type: " + question.inputType());
        };
        boolean matches = minimum ? comparison >= 0 : maximum ? comparison <= 0 : comparison == 0;
        return matches ? ELIGIBLE : INELIGIBLE;
    }
}
