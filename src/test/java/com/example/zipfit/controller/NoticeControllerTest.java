package com.example.zipfit.controller;

import com.example.zipfit.domain.InputField;
import com.example.zipfit.error.GlobalExceptionHandler;
import com.example.zipfit.repository.InputFieldRepository;
import com.example.zipfit.repository.NoticeRepository;
import com.example.zipfit.service.ExtraQuestionService;
import com.example.zipfit.service.NoticeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NoticeControllerTest {
    private static final String URL = "/notices/{noticeId}/extra-questions";
    private static final long NOTICE_ID = 29L;

    // DB 대신 각 테스트에서 정한 조회 결과를 반환하는 저장소를 사용한다.
    private final NoticeRepository notices = mock(NoticeRepository.class);
    private final InputFieldRepository inputFields = mock(InputFieldRepository.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        // 실제 컨트롤러와 서비스, 공통 예외 처리기를 연결해 HTTP 응답을 확인한다.
        var service = new ExtraQuestionService(notices, inputFields, JsonMapper.builder().build());
        mvc = MockMvcBuilders.standaloneSetup(new NoticeController(service, mock(NoticeService.class)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void 질문_목록_조회() throws Exception {
        // 숫자형 질문을 하나 만들고, 숫자 옆에 표시할 단위를 '회'로 지정한다.
        var payments = field("PAYMENT_COUNT", "청약통장에 몇 회 납입했나요?", "NUMBER");
        when(payments.getUnit()).thenReturn("회");

        // 선택형 질문에는 DB가 돌려주는 것처럼 선택지 두 개를 JSON 문자열로 준비한다.
        var residence = field("SEOUL_RESIDENCE", "현재 서울에 거주하나요?", "SELECT");
        when(residence.getChoiceOptions()).thenReturn("""
                [{"value":"YES","label":"예"},{"value":"NO","label":"아니오"}]
                """);
        // 공고 29번이 존재하고, 질문 저장소가 위의 두 질문을 돌려준다고 설정한다.
        when(notices.existsById(NOTICE_ID)).thenReturn(true);
        when(inputFields.findExtraQuestionsByNoticeId(NOTICE_ID)).thenReturn(List.of(payments, residence));

        // Postman에서 하는 것처럼 주소의 {noticeId}에 29를 넣어 GET 요청을 보낸다.
        mvc.perform(get(URL, NOTICE_ID))
                // HTTP 응답이 200이고, 본문에 추가 질문 조회 성공 코드가 있는지 확인한다.
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("EXTRA_QUESTIONS_FETCHED"))
                // $.data는 응답 본문의 질문 목록이다. 목록에 두 건이 들어 있어야 한다.
                .andExpect(jsonPath("$.data.length()").value(2))
                // data[0]은 첫 번째 질문이다. 질문 코드, 문구, 단위를 확인한다.
                .andExpect(jsonPath("$.data[0].inputCode").value("PAYMENT_COUNT"))
                .andExpect(jsonPath("$.data[0].question").value("청약통장에 몇 회 납입했나요?"))
                .andExpect(jsonPath("$.data[0].unit").value("회"))
                // 숫자형은 값을 직접 입력하므로 선택지 필드가 생략되는지 확인한다.
                .andExpect(jsonPath("$.data[0].choiceOptions").doesNotHaveJsonPath())
                // data[1]은 두 번째 질문이다. DB의 선택지 문자열이 실제 JSON 배열로 바뀌었는지 확인한다.
                .andExpect(jsonPath("$.data[1].inputType").value("SELECT"))
                .andExpect(jsonPath("$.data[1].choiceOptions[0].value").value("YES"))
                .andExpect(jsonPath("$.data[1].choiceOptions[1].label").value("아니오"));
    }

    @Test
    void 질문_없음() throws Exception {
        // 공고는 존재하지만, 질문 저장소에는 연결된 질문이 없다고 설정한다.
        when(notices.existsById(NOTICE_ID)).thenReturn(true);
        when(inputFields.findExtraQuestionsByNoticeId(NOTICE_ID)).thenReturn(List.of());

        // 이 공고로 GET을 보내면 조회 자체는 성공한다. data가 배열이고 비어 있는지 확인한다.
        mvc.perform(get(URL, NOTICE_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void 공고_없음() throws Exception {
        // 이번에는 주소에 넣은 공고 번호가 DB에 없다고 설정한다.
        when(notices.existsById(NOTICE_ID)).thenReturn(false);

        // GET을 보내면 HTTP 404와 공고 없음 오류 코드가 와야 한다.
        mvc.perform(get(URL, NOTICE_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOTICE_NOT_FOUND"));
        // 없는 공고의 질문까지 조회하지 않았는지 확인한다.
        verifyNoInteractions(inputFields);
    }

    @ParameterizedTest
    // 문자, 0, 음수를 하나씩 넘겨 아래 테스트를 총 세 번 실행한다.
    @ValueSource(strings = {"abc", "0", "-1"})
    void 공고_번호_오류(String noticeId) throws Exception {
        // 전달받은 값을 URL에 그대로 넣고, 컨트롤러가 400과 입력 오류 코드를 반환하는지 확인한다.
        mvc.perform(get(URL, noticeId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        // 주소 값 검증에서 끝났으므로 공고와 질문을 조회하지 않았는지 확인한다.
        verifyNoInteractions(notices, inputFields);
    }

    private static InputField field(String code, String question, String type) {
        // 서비스가 질문 코드, 문구, 입력 형식을 읽으면 준비한 값을 돌려주는 가짜 질문이다.
        var field = mock(InputField.class);
        when(field.getInputCode()).thenReturn(code);
        when(field.getQuestionTemplate()).thenReturn(question);
        when(field.getInputType()).thenReturn(type);
        return field;
    }
}
