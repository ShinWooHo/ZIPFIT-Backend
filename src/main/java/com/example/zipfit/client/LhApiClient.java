package com.example.zipfit.client;

import com.example.zipfit.dto.lh.LhNoticeItem;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 LH 공공데이터 API를 부르는 클래스
 요청 보내고 응답 받아오기만 하고 저장은 Service
 */


@Component
@RequiredArgsConstructor
public class LhApiClient {
    @Value("${lh.api-key}")
    private String apiKey;

    @Value("${lh.base-url}")
    private String baseUrl;

    private final RestClient restClient = RestClient.create();

    private final JsonMapper jsonMapper;       // ② 새로 추가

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
    /**
     공고 목록 조회 (API #1에서 씀)
     지금은 응답 모양을 보려고 String 그대로 돌려줌.
     <p>
     st 수집 시작일
     ed 수집 마감일
     tp 공고유형
     */

    public String fetchNoticeList(String startDate, String endDate, String uppAisTpCd) {
        return restClient.get()
                .uri(baseUrl + "/lhLeaseNoticeInfo1/lhLeaseNoticeInfo1"
                                + "?serviceKey={key}&PG_SZ=10&PAGE=1"
                                + "&PAN_ST_DT=" +
                                "{st}&PAN_ED_DT=" +
                                "{ed}&UPP_AIS_TP_CD=" +
                                "{tp}",
                        apiKey, startDate, endDate, uppAisTpCd).retrieve()
                .body(String.class);
    }
}