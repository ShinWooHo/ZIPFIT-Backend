package com.example.zipfit.controller.input;

import com.example.zipfit.common.exception.GlobalExceptionHandler;
import com.example.zipfit.entity.InputField;
import com.example.zipfit.repository.input.InputFieldRepository;
import com.example.zipfit.service.input.InputFieldService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GET /input-fields의 실패 응답을 확인한다.
 * 실제 DB 대신 모의 Repository로 실패를 만들고 컨트롤러, 서비스, 예외 처리기를 연결한다.
 */
class InputFieldControllerTest {
    private final InputFieldRepository repository = mock(InputFieldRepository.class);
    private MockMvc mvc;

    // 각 테스트에서 실제 서버를 띄우지 않고 MockMvc로 HTTP 요청과 응답을 검증한다.
    @BeforeEach
    void setUp() {
        var service = new InputFieldService(repository, JsonMapper.builder().build());
        mvc = MockMvcBuilders.standaloneSetup(new InputFieldController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void returns503WhenRequiredFieldsAreMissing() throws Exception {
        // 초기 데이터가 없어서 필수 항목을 조회할 수 없는 상황이다.
        when(repository.findByBasicTrueAndInputCodeIn(anyList())).thenReturn(List.of());

        expectUnavailable("INPUT_FIELDS_UNAVAILABLE");
    }

    @Test
    void returns503WhenChoiceJsonIsMalformed() throws Exception {
        // 개수 검사를 통과할 만큼 행을 만들고, 두 번째 행의 JSON을 깨뜨려 파싱 실패를 재현한다.
        var fields = List.of(
                field("BIRTH_DATE", "DATE", null),
                field("OCCUPATION_GROUPS", "MULTI", "대학생|취업준비생"),
                field("HOMELESS_SELF", "SELECT", null),
                field("HOMELESS_HOUSEHOLD", "SELECT", null),
                field("HOUSEHOLD_SIZE", "NUMBER", null),
                field("MONTHLY_INCOME", "NUMBER", null),
                field("TOTAL_ASSETS", "NUMBER", null),
                field("CAR_VALUE", "NUMBER", null)
        );
        when(repository.findByBasicTrueAndInputCodeIn(anyList())).thenReturn(fields);

        expectUnavailable("INPUT_FIELDS_UNAVAILABLE");
    }

    @Test
    void returns503WhenDatabaseCannotBeReached() throws Exception {
        when(repository.findByBasicTrueAndInputCodeIn(anyList()))
                // 실제 개발 DB를 끄지 않고 조회 시 연결 예외가 발생한 상황을 재현한다.
                .thenThrow(new DataAccessResourceFailureException("test database unavailable"));

        expectUnavailable("DATA_UNAVAILABLE");
    }

    // HTTP 상태와 JSON 본문의 상태 및 오류 코드를 모두 확인한다.
    private void expectUnavailable(String code) throws Exception {
        mvc.perform(get("/input-fields"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.code").value(code));
    }

    // 테스트에 필요한 엔티티 속성만 설정한 모의 DB 행을 만든다.
    private static InputField field(String code, String type, String options) {
        var field = mock(InputField.class);
        when(field.getInputCode()).thenReturn(code);
        when(field.getInputType()).thenReturn(type);
        when(field.getChoiceOptions()).thenReturn(options);
        return field;
    }
}
