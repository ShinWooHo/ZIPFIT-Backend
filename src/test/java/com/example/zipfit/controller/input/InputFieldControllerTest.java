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
 * 기본 입력 화면에 보여줄 질문 목록을 불러오지 못할 때의 응답을 확인해요.
 * 가짜 저장소로 빈 목록, 깨진 선택지, DB 연결 실패를 각각 만들어요.
 * MockMvc가 GET /input-fields 요청을 전달하면 실제 컨트롤러, 서비스, 예외 처리기가 응답을 만들어요.
 */
class InputFieldControllerTest {
    private final InputFieldRepository repository = mock(InputFieldRepository.class); // DB 대신 테스트에서 정한 결과를 돌려주는 가짜 저장소예요.
    private MockMvc mvc; // 실제 서버를 띄우지 않고 HTTP 요청과 응답을 확인하는 도구예요.

    @BeforeEach // 아래 준비 코드를 테스트가 시작되기 전에 매번 실행해요.
    void setUp() { // 가짜 저장소를 실제 서비스에 연결해요.
        var service = new InputFieldService(repository, JsonMapper.builder().build()); // 실제 서비스가 선택지 JSON을 읽는 방식도 함께 시험해요.
        mvc = MockMvcBuilders.standaloneSetup(new InputFieldController(service)) // 컨트롤러가 GET 요청을 받게 해요.
                .setControllerAdvice(new GlobalExceptionHandler()) // 서비스에서 오류가 나면 실제 예외 처리기가 JSON 응답을 만들어요.
                .build(); // 테스트 요청을 보낼 준비를 마쳐요.
    }

    @Test // 첫 번째 상황은 DB에 필수 질문이 하나도 없는 경우예요.
    void returns503WhenRequiredFieldsAreMissing() throws Exception {
        // 가짜 저장소가 질문을 조회하면 빈 목록을 돌려주게 해요.
        when(repository.findByBasicTrueAndInputCodeIn(anyList())).thenReturn(List.of());

        expectUnavailable("INPUT_FIELDS_UNAVAILABLE"); // 질문을 불러올 수 없다는 503 응답을 기대해요.
    }

    @Test // 두 번째 상황은 질문 8개가 있지만 직업 선택지의 형식이 잘못된 경우예요.
    void returns503WhenChoiceJsonIsMalformed() throws Exception {
        // 질문 개수 검사를 통과시켜야 서비스가 선택지 JSON을 읽는 단계까지 가요.
        var fields = List.of(
                field("BIRTH_DATE", "DATE", null), // 생년월일 질문이에요.
                field("OCCUPATION_GROUPS", "MULTI", "대학생|취업준비생"), // 직업 선택지에 일부러 JSON 배열 대신 잘못된 문자열을 넣어요.
                field("HOMELESS_SELF", "SELECT", null), // 본인이 무주택인지 묻는 질문이에요.
                field("HOMELESS_HOUSEHOLD", "SELECT", null), // 가구원이 무주택인지 묻는 질문이에요.
                field("HOUSEHOLD_SIZE", "NUMBER", null), // 가구원 수를 묻는 질문이에요.
                field("MONTHLY_INCOME", "NUMBER", null), // 월소득을 묻는 질문이에요.
                field("TOTAL_ASSETS", "NUMBER", null), // 총자산을 묻는 질문이에요.
                field("CAR_VALUE", "NUMBER", null) // 자동차 가액을 묻는 질문이에요.
        );
        when(repository.findByBasicTrueAndInputCodeIn(anyList())).thenReturn(fields); // 가짜 저장소가 위 질문 목록을 돌려주게 해요.

        expectUnavailable("INPUT_FIELDS_UNAVAILABLE"); // 선택지를 읽지 못하면 질문 목록을 불러올 수 없다는 503을 기대해요.
    }

    @Test // 세 번째 상황은 DB 연결 문제로 질문 조회 자체가 실패한 경우예요.
    void returns503WhenDatabaseCannotBeReached() throws Exception {
        when(repository.findByBasicTrueAndInputCodeIn(anyList())) // 서비스가 질문 목록을 조회하려고 하면 아래 오류를 내게 해요.
                .thenThrow(new DataAccessResourceFailureException("test database unavailable")); // 실제 DB를 건드리지 않고 연결 실패를 흉내 내요.

        expectUnavailable("DATA_UNAVAILABLE"); // 공통 예외 처리기가 연결 실패를 503으로 바꾸는지 확인해요.
    }

    @Test
    void returnsManwonForAllMonetaryFieldsWithLegacyUnits() throws Exception {
        String occupations = """
                [{"value":"STUDENT","label":"대학생"},
                 {"value":"JOB_SEEKER","label":"취업준비생"},
                 {"value":"EARLY_CAREER","label":"사회초년생"},
                 {"value":"NONE","label":"해당없음"}]
                """;
        String housing = """
                [{"value":"TRUE","label":"예"},
                 {"value":"FALSE","label":"아니오"},
                 {"value":"UNKNOWN","label":"모름"}]
                """;
        var householdSize = field("HOUSEHOLD_SIZE", "NUMBER", null);
        when(householdSize.getUnit()).thenReturn("명");
        var monetaryFields = List.of(
                field("MONTHLY_INCOME", "NUMBER", null),
                field("TOTAL_ASSETS", "NUMBER", null),
                field("CAR_VALUE", "NUMBER", null)
        );
        for (var monetaryField : monetaryFields) {
            when(monetaryField.getUnit()).thenReturn("원");
        }
        var fields = List.of(
                field("BIRTH_DATE", "DATE", null),
                field("OCCUPATION_GROUPS", "MULTI", occupations),
                field("HOMELESS_SELF", "SELECT", housing),
                field("HOMELESS_HOUSEHOLD", "SELECT", housing),
                householdSize,
                monetaryFields.get(0), monetaryFields.get(1), monetaryFields.get(2)
        );
        when(repository.findByBasicTrueAndInputCodeIn(anyList())).thenReturn(fields);

        mvc.perform(get("/input-fields"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[4].unit").value("명"))
                .andExpect(jsonPath("$.data[5].unit").value("만원"))
                .andExpect(jsonPath("$.data[6].unit").value("만원"))
                .andExpect(jsonPath("$.data[7].unit").value("만원"));
    }

    // 실패 테스트에서 공통으로 확인할 응답을 한곳에 모아요.
    private void expectUnavailable(String code) throws Exception {
        mvc.perform(get("/input-fields")) // 화면에서 질문 목록을 요청하듯 GET 요청을 보내요.
                .andExpect(status().isServiceUnavailable()) // HTTP 상태가 503인지 확인해요.
                .andExpect(jsonPath("$.success").value(false)) // JSON 본문에 실패라고 표시됐는지 확인해요.
                .andExpect(jsonPath("$.status").value(503)) // JSON 본문의 상태값도 503인지 확인해요.
                .andExpect(jsonPath("$.code").value(code)); // 각 테스트에서 기대한 오류 이름인지 확인해요.
    }

    // 서비스가 읽는 값만 채운 가짜 질문 한 줄을 만들어요.
    private static InputField field(String code, String type, String options) {
        var field = mock(InputField.class); // DB에 저장된 질문처럼 동작하는 객체를 만들어요.
        when(field.getInputCode()).thenReturn(code); // 질문의 이름표를 읽으면 전달받은 코드를 돌려줘요.
        when(field.getInputType()).thenReturn(type); // 날짜, 숫자, 선택지 같은 입력 종류를 돌려줘요.
        when(field.getChoiceOptions()).thenReturn(options); // 서비스가 읽어볼 선택지 원문을 돌려줘요.
        return field; // 준비한 질문을 테스트 목록에 넣을 수 있게 넘겨줘요.
    }
}
