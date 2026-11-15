package com.example.zipfit.service;

import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.error.ErrorCode;
import com.example.zipfit.dto.input.FindAllBasicInputFieldResponseDto;
import com.example.zipfit.dto.input.FindAllBasicInputFieldResponseDto.ChoiceOption;
import com.example.zipfit.dto.input.FindAllBasicInputFieldResponseDto.SubField;
import com.example.zipfit.domain.InputField;
import com.example.zipfit.constant.HousingAnswer;
import com.example.zipfit.constant.Occupation;
import com.example.zipfit.repository.InputFieldRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class InputFieldService {
    // 이 목록은 조회할 기본 항목 8개의 범위와 화면 표시 순서를 함께 정의한다.
    // 혼인 상태와 혼인일은 회원가입 화면에서 받는다.
    private static final List<String> PROFILE_INPUT_CODES = List.of(
            "BIRTH_DATE", "OCCUPATION_GROUPS", "HOMELESS_SELF", "HOMELESS_HOUSEHOLD",
            "HOUSEHOLD_SIZE", "MONTHLY_INCOME", "TOTAL_ASSETS", "CAR_VALUE"
    );

    private final InputFieldRepository inputFieldRepository;
    private final JsonMapper jsonMapper;

    // 읽기 전용 트랜잭션에서 DB 조회와 응답 변환을 처리한다.
    @Transactional(readOnly = true)
    public List<FindAllBasicInputFieldResponseDto> getBasicInputFields() {
        var fields = inputFieldRepository.findByBasicTrueAndInputCodeIn(PROFILE_INPUT_CODES);
        // 필수 항목이 빠진 폼을 보내면 사용자가 입력을 끝낼 수 없으므로 누락을 오류로 처리한다.
        if (fields.size() != PROFILE_INPUT_CODES.size()) {
            var foundCodes = fields.stream().map(InputField::getInputCode).toList();
            log.warn("Missing profile input fields: {}",
                    PROFILE_INPUT_CODES.stream().filter(code -> !foundCodes.contains(code)).toList());
            throw new BusinessException(ErrorCode.INPUT_FIELDS_UNAVAILABLE);
        }
        // DB 조회 순서와 관계없이 화면의 순서를 유지하고 엔티티를 응답 DTO로 변환한다.
        return fields.stream()
                .sorted(Comparator.comparingInt(field -> PROFILE_INPUT_CODES.indexOf(field.getInputCode())))
                .map(this::toResponse)
                .toList();
    }

    // 선택지 누락이나 손상으로 입력할 수 없는 폼이 반환되는 것을 막는다.
    private List<ChoiceOption> readOptions(InputField field) {
        // 표시 문구는 DB에서 관리하고, 선택 코드는 저장 DTO와 같은 enum을 사용한다.
        Set<String> expectedCodes = switch (field.getInputCode()) {
            case "OCCUPATION_GROUPS" -> enumNames(Occupation.values());
            case "HOMELESS_SELF", "HOMELESS_HOUSEHOLD" -> enumNames(HousingAnswer.values());
            default -> Set.of();
        };
        // 입력 형식도 함께 검사해 프론트가 항목에 맞는 컨트롤을 그리도록 한다.
        String expectedType = switch (field.getInputCode()) {
            case "OCCUPATION_GROUPS" -> "MULTI";
            case "HOMELESS_SELF", "HOMELESS_HOUSEHOLD" -> "SELECT";
            case "BIRTH_DATE" -> "DATE";
            default -> "NUMBER";
        };
        // DATE와 NUMBER는 선택지가 없으므로 null이나 빈 문자열을 빈 목록으로 읽는다.
        String raw = field.getChoiceOptions();
        try {
            List<ChoiceOption> options = raw == null || raw.isBlank()
                    ? List.of()
                    : jsonMapper.readValue(raw, new TypeReference<List<ChoiceOption>>() {});
            // 목록 크기와 코드 집합을 함께 비교하면 누락, 오타, 중복을 확인할 수 있다.
            if (expectedType.equals(field.getInputType()) && options != null
                    && options.size() == expectedCodes.size()
                    && options.stream().allMatch(option -> option != null
                            && option.value() != null && !option.value().isBlank()
                            && option.label() != null && !option.label().isBlank())
                    && options.stream().map(ChoiceOption::value).collect(Collectors.toSet()).equals(expectedCodes)) {
                return options;
            }
        } catch (JacksonException e) {
            // 잘못된 DB 원문은 응답과 로그에 넣지 않는다.
        }
        // 로그에는 확인할 항목 코드만 남기고 호출자에게는 공통 오류를 반환한다.
        log.warn("Invalid choice options for input code {}", field.getInputCode());
        throw new BusinessException(ErrorCode.INPUT_FIELDS_UNAVAILABLE);
    }

    private static Set<String> enumNames(Enum<?>[] values) {
        return Arrays.stream(values).map(Enum::name).collect(Collectors.toSet());
    }

    // 검증을 통과한 항목 정의를 프론트에서 바로 읽을 수 있는 응답 형식으로 변환한다.
    private FindAllBasicInputFieldResponseDto toResponse(InputField field) {
        List<ChoiceOption> options = readOptions(field);

        // 자산과 자동차 가액은 항목 하나에 본인 명의와 세대 합산 두 입력칸을 표시한다.
        List<SubField> subFields = switch (field.getInputCode()) {
            case "TOTAL_ASSETS" -> List.of(
                    new SubField("totalAssetsSelf", "본인 명의"),
                    new SubField("totalAssetsHousehold", "세대 합산")
            );
            case "CAR_VALUE" -> List.of(
                    new SubField("carValueSelf", "본인 명의"),
                    new SubField("carValueHousehold", "세대 합산")
            );
            default -> List.of();
        };

        // 금액 입력 계약은 만원 단위다. 기존 DB의 단위가 '원'이어도 이 계약을 유지한다.
        String unit = switch (field.getInputCode()) {
            case "MONTHLY_INCOME", "TOTAL_ASSETS", "CAR_VALUE" -> "만원";
            default -> field.getUnit();
        };

        return new FindAllBasicInputFieldResponseDto(
                field.getInputCode(), field.getLabel(), field.getInputType(),
                options, unit, subFields
        );
    }
}
