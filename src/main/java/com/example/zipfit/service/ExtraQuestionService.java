package com.example.zipfit.service;

import com.example.zipfit.domain.InputField;
import com.example.zipfit.dto.input.ExtraQuestionResponse;
import com.example.zipfit.dto.input.FindAllBasicInputFieldResponseDto.ChoiceOption;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.repository.InputFieldRepository;
import com.example.zipfit.repository.NoticeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.HashSet;
import java.util.List;

/**
 * NoticeController에서 공고 번호를 받는다.
 * NoticeRepository로 공고의 존재를 확인하고 InputFieldRepository에서 질문 정의를 읽는다.
 * DB에서 읽은 InputField를 화면에 보낼 ExtraQuestionResponse로 변환해 컨트롤러에 돌려준다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExtraQuestionService {
    private final NoticeRepository noticeRepository;
    private final InputFieldRepository inputFieldRepository;
    private final JsonMapper jsonMapper;

    // 공고와 질문을 DB에서 읽는 작업을 하나의 읽기 전용 트랜잭션 안에서 처리한다.
    @Transactional(readOnly = true)
    public List<ExtraQuestionResponse> findByNoticeId(long noticeId) {
        // 존재하지 않는 공고는 404로 처리한다. 공고가 있고 연결된 질문이 없으면 빈 목록을 반환한다.
        if (!noticeRepository.existsById(noticeId)) {
            throw new BusinessException(ErrorCode.NOTICE_NOT_FOUND);
        }
        // 다음은 InputFieldRepository의 findExtraQuestionsByNoticeId()를 보면 된다. 어떤 질문을 고르는지 SQL에 나와 있다.
        return inputFieldRepository.findExtraQuestionsByNoticeId(noticeId).stream()
                // SQL 결과가 돌아오면 이 파일의 toResponse()에서 질문 하나씩 응답 객체로 바꾼다.
                .map(this::toResponse)
                .toList();
    }

    private ExtraQuestionResponse toResponse(InputField field) {
        // question_template에 화면에서 물어볼 문구가 들어 있다. 비어 있으면 항목 이름을 사용한다.
        String question = field.getQuestionTemplate();
        if (question == null || question.isBlank()) {
            question = field.getLabel();
        }
        // 질문 문구나 입력 형식이 없으면 화면에서 질문을 보여주거나 답을 받기 어렵다.
        if (question == null || question.isBlank() || field.getInputType() == null) {
            throw invalidDefinition(field);
        }
        // 확인 방법 · 사이트는 input_field에 적어 둔 값을 그대로 보낸다 (없으면 응답에서 빠짐)
        return new ExtraQuestionResponse(
                field.getInputCode(), field.getLabel(), question, field.getInputType(),
                readOptions(field), field.getUnit(), field.getCheckMethod(), field.getCheckUrl()
        );
    }

    private List<ChoiceOption> readOptions(InputField field) {
        // DB에는 선택지가 [{"value":"YES","label":"예"}] 같은 JSON 문자열로 저장된다.
        // JsonMapper로 문자열을 ChoiceOption 목록으로 읽어야 응답에 JSON 배열로 담을 수 있다.
        String raw = field.getChoiceOptions();
        List<ChoiceOption> options;
        try {
            options = raw == null || raw.isBlank()
                    ? List.of()
                    : jsonMapper.readValue(raw, new TypeReference<List<ChoiceOption>>() {});
        } catch (JacksonException e) {
            throw invalidDefinition(field);
        }

        // 날짜와 숫자는 직접 입력한다. 단일 선택과 복수 선택은 화면에 표시할 선택지가 필요하다.
        boolean validOptions = switch (field.getInputType()) {
            // 거주 지역(REGION)도 글자로 직접 입력하므로 선택지가 없다.
            case "DATE", "NUMBER", "REGION" -> options != null && options.isEmpty();
            case "SELECT", "MULTI" -> options != null && !options.isEmpty() && hasUniqueOptions(options);
            default -> false;
        };
        if (!validOptions) {
            throw invalidDefinition(field);
        }
        return options;
    }

    private boolean hasUniqueOptions(List<ChoiceOption> options) {
        // value는 서버가 답을 식별하는 코드이고 label은 화면에 보이는 문구다.
        // HashSet에 이미 담긴 value를 추가하면 false가 돌아오므로 중복 선택 코드를 찾을 수 있다.
        var values = new HashSet<String>();
        return options.stream().allMatch(option -> option != null
                && option.value() != null && !option.value().isBlank()
                && option.label() != null && !option.label().isBlank()
                && values.add(option.value()));
    }

    private BusinessException invalidDefinition(InputField field) {
        // 서버 로그에 문제가 생긴 질문 코드를 남기고 클라이언트에는 공통 503 오류를 반환한다.
        log.warn("Invalid extra question definition for input code {}", field.getInputCode());
        return new BusinessException(ErrorCode.EXTRA_QUESTIONS_UNAVAILABLE);
    }
}
