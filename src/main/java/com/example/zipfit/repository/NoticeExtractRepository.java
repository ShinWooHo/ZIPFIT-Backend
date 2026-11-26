package com.example.zipfit.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import org.springframework.jdbc.support.KeyHolder;
import org.springframework.jdbc.support.GeneratedKeyHolder;

@Repository
@RequiredArgsConstructor
public class NoticeExtractRepository { // 추출 실행 기록과 자격 규칙 저장
    private final JdbcClient jdbcClient;

    public long insertRun(long noticeId, String model, String stage, String result,
                          int inputTokens, int outputTokens) {
        KeyHolder keyHolder = new GeneratedKeyHolder(); // DB가 만든 run_id를 받을 그릇
        jdbcClient.sql("""
                INSERT INTO extraction_run
                    (notice_id, model, stage, result, input_tokens, output_tokens, created_at)
                VALUES (:noticeId, :model, :stage, :result, :inputTokens, :outputTokens, NOW())
                """)
                .param("noticeId", noticeId)
                .param("model", model)
                .param("stage", stage)
                .param("result", result)
                .param("inputTokens", inputTokens)
                .param("outputTokens", outputTokens)
                .update(keyHolder);
        return keyHolder.getKey().longValue();
    }
}