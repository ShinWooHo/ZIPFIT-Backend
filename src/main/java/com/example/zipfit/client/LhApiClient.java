package com.example.zipfit.client;

import com.example.zipfit.dto.lh.LhNoticeItem;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.time.Duration;

/**
 LH 공공데이터 API를 부르는 클래스
 요청 보내고 응답 받아오기만 하고 저장은 Service
 */


@Slf4j
@Component
@RequiredArgsConstructor
public class LhApiClient {
    @Value("${lh.api-key}")
    private String apiKey; // api키 받아 작동

    @Value("${lh.base-url}")
    private String baseUrl; // 요청할 주소

    private final RestClient restClient = RestClient.builder() //api키로 공고문 정보 요청
            .requestFactory(makeFactory()) //20초 넘게 답 없으면 에러
            .build();

    private static SimpleClientHttpRequestFactory makeFactory() { // 한번씩 답을 안주거나 너무 늦게 주는 경우 20초 제한
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofSeconds(20));
        f.setReadTimeout(Duration.ofSeconds(20));
        return f;
    }

    private final JsonMapper jsonMapper;       // Json글자를 자바객체로 변환

    public List<LhNoticeItem> parseNoticeList(String body) {
        JsonNode root = jsonMapper.readTree(body);              // ④
        List<LhNoticeItem> items = new ArrayList<>();

        for (JsonNode block : root) {                            // ⑤
            for (Map.Entry<String, JsonNode> entry : block.properties()) {   // ⑥
                if (entry.getKey().startsWith("dsList")) {       // ⑦
                    for (JsonNode row : entry.getValue()) {      // ⑧
                        items.add(jsonMapper.treeToValue(row, LhNoticeItem.class));  // ⑨
                    }
                }
            }
        }
        return items;
    }

    // 응답에서 이름이 정확히 blockName인 블록의 줄들을 type 객체 목록으로 바꿈
    public <T> List<T> parseBlock(String body, String blockName, Class<T> type) {
        JsonNode root = jsonMapper.readTree(body);
        List<T> rows = new ArrayList<>();
        for (JsonNode block : root) {                       // 배열 속 블록 묶음 하나씩
            JsonNode found = block.get(blockName);          // 그 묶음에 원하는 블록이 있나
            if (found != null) {
                for (JsonNode row : found) {                // 블록 안의 줄 하나씩
                    rows.add(jsonMapper.treeToValue(row, type));
                }
            }
        }
        return rows;
    }

    // LH 호출: 통신 실패 시 쉬었다가 최대 3번까지 다시 시도
    private <T> T getWithRetry(Class <T> type, String uri, Object... args) {// type 추가(응답을 븓을 형태)
        for (int attempt = 1; attempt <= 3; attempt++) {                       // 1~3번째 시도
            try {
                return restClient.get().uri(uri, args).retrieve().body(type);  // 성공하면 바로 응답 반환
            } catch (ResourceAccessException e) {                              // 연결 끊김·타임아웃이면 여기로
                String reason = e.getMostSpecificCause().getClass().getSimpleName();   // 에러 종류 이름만 (키 노출 방지)
                log.warn("LH 호출 실패 {}번째: {}", attempt, reason);
                if (attempt == 3) {                                            // 3번 다 실패하면 포기
                    throw e;
                }
                try {
                    Thread.sleep(2000L * attempt);                             // 2초, 4초씩 점점 길게 대기
                } catch (InterruptedException ie) {                            // 대기 중 앱 종료 신호가 오면
                    Thread.currentThread().interrupt();                        // 종료 신호를 다시 표시하고
                    throw e;                                                   // 재시도 중단
                }
            }
        }
        throw new IllegalStateException("여기는 오지 않음");                      // 문법상 필요한 마무리 줄
    }

    //첨부파일 원본 바이트 받기(api #4)
    public byte[]downloadFile(String fileurl){
        return getWithRetry(byte[].class, fileurl);
    }

    /**
     공고 목록 조회 (API #1에서 씀)
     지금은 응답 모양을 보려고 String 그대로 돌려줌.
     <p>
     st 수집 시작일
     ed 수집 마감일
     tp 공고유형
     */

    public String fetchNoticeList(String startDate, String endDate, String uppAisTpCd, int page) {   // page: 몇페이지인지
        return getWithRetry(String.class,baseUrl + "/lhLeaseNoticeInfo1/lhLeaseNoticeInfo1"      // 재시도 붙은 호출로 목록 요청
                        + "?serviceKey={key}&PG_SZ=10&PAGE={page}"                  // 키, 한 페이지 10개, 페이지 번호
                        + "&PAN_ST_DT={st}&PAN_ED_DT={ed}&UPP_AIS_TP_CD={tp}",     // 시작일, 마감일, 공고유형
                apiKey, page, startDate, endDate, uppAisTpCd);                     // 빈칸에 순서대로 들어갈 값
    }

    // 위와 같되 공고 상태(공고중, 접수중, 정정공고중 등) 하나로 걸러서 받음. 접수마감이 아닌 공고만 받을 때 씀
    public String fetchNoticeList(String startDate, String endDate, String uppAisTpCd, String status, int page) {
        return getWithRetry(String.class, baseUrl + "/lhLeaseNoticeInfo1/lhLeaseNoticeInfo1"
                        + "?serviceKey={key}&PG_SZ=10&PAGE={page}"
                        + "&PAN_ST_DT={st}&PAN_ED_DT={ed}&UPP_AIS_TP_CD={tp}&PAN_SS={ss}",   // PAN_SS: 공고상태
                apiKey, page, startDate, endDate, uppAisTpCd, status);
    }

    /**
     공고 상세 조회 (API #2에서 씀)
     목록에서 받은 코드 5개를 그대로 넘겨야 함
     splInfTpCd
     ccrCnntSysDsCd

     */
    public String fetchNoticeDetail(String panId, String splInfTpCd, String ccrCnntSysDsCd, // 공고 상세정보
                                    String uppAisTpCd, String aisTpCd) {
        return getWithRetry(String.class,baseUrl + "/lhLeaseNoticeDtlInfo1/getLeaseNoticeDtlInfo1"    // 상세 API 주소
                        + "?serviceKey={key}&PAN_ID={pan}"                                 // 키, 공고 번호
                        + "&SPL_INF_TP_CD={spl}&CCR_CNNT_SYS_DS_CD={ccr}"                  // 공급정보·연계시스템 코드
                        + "&UPP_AIS_TP_CD={upp}&AIS_TP_CD={ais}",                          // 공고유형·세부유형 코드
                apiKey, panId, splInfTpCd, ccrCnntSysDsCd, uppAisTpCd, aisTpCd);           // 받아 채우기
    }

    /**
     공고 공급정보 조회 (API #3에서 씀)
     상세와 같은 코드 5개를 넘김
     */
    public String fetchSupplyInfo(String panId, String splInfTpCd, String ccrCnntSysDsCd,
                                  String uppAisTpCd, String aisTpCd) {
        return getWithRetry(String.class,baseUrl + "/lhLeaseNoticeSplInfo1/getLeaseNoticeSplInfo1"   // 공급정보 API 주소
                        + "?serviceKey={key}&PAN_ID={pan}"
                        + "&SPL_INF_TP_CD={spl}&CCR_CNNT_SYS_DS_CD={ccr}"
                        + "&UPP_AIS_TP_CD={upp}&AIS_TP_CD={ais}",
                apiKey, panId, splInfTpCd, ccrCnntSysDsCd, uppAisTpCd, aisTpCd);
    }
}