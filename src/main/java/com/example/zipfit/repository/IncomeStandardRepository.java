package com.example.zipfit.repository;

import com.example.zipfit.service.IncomeBaseTable;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class IncomeStandardRepository { // 소득 기준표(income_standard) 조회
    private final JdbcClient jdbcClient;

    // 표 전체. 연도마다 기준 종류 2개 x 가구원 수 8줄이라 통째로 읽어도 작다
    public List<IncomeBaseTable.Entry> findAll() {
        return jdbcClient.sql("""
                SELECT std_year, basis, household_size, amount_100pct
                FROM income_standard
                WHERE std_year IS NOT NULL AND basis IS NOT NULL
                  AND household_size IS NOT NULL AND amount_100pct IS NOT NULL
                """)
                .query((rs, row) -> new IncomeBaseTable.Entry(
                        rs.getInt("std_year"), rs.getString("basis"),
                        rs.getInt("household_size"), rs.getLong("amount_100pct")))
                .list();
    }
}
