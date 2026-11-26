package com.example.zipfit.service;

import java.io.IOException;
import java.nio.file.Path;

import org.springframework.stereotype.Service;

import com.example.zipfit.client.NoticeExtractClient;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class NoticeExtractService { // 공고문 pdf에서 자격 조건 추출
    private final NoticePdfTextExtractor textExtractor; // 글자 수 확인용
    private final NoticeExtractClient client; // 클로드 호출
    private final JsonMapper jsonMapper; // json 글자 자바객체로 변환

    // 추출 결과 및 토큰 사용량
    public record ExtractResult(NoticeExtraction extraction, int inputTokens, int outputTokens){
    }

    // pdf 1건을 한 모델로 추출, 글자를 못 읽는 pdf면 null
    public ExtractResult extractOnce(String model, Path pdf) throws IOException{
        if(textExtractor.isUnreadable(textExtractor.extract(pdf))) {
            return null; // 이미지pdf는 보내지 않고 확인 필요로 넘김
        }

        NoticeExtractClient.ExtractAnswer answer = client.send(
                model, pdf, NoticeExtractPrompt.PROMPT, NoticeExtractSchema.schema()
        );

        NoticeExtraction extraction = jsonMapper.readValue(answer.text(), NoticeExtraction.class);

        return new ExtractResult(extraction, answer.inputTokens(), answer.outputTokens());
    }
}