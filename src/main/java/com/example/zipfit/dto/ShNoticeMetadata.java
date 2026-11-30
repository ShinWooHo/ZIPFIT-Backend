package com.example.zipfit.dto;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME;

public record ShNoticeMetadata(
        @Size(max = 40) String supplyType,
        @Size(max = 50) String region,
        @DateTimeFormat(iso = DATE_TIME) LocalDateTime noticeDate,
        @DateTimeFormat(iso = DATE_TIME) LocalDateTime postDate,
        @DateTimeFormat(iso = DATE_TIME) LocalDateTime closeDate,
        @DateTimeFormat(iso = DATE_TIME) LocalDateTime applyStartDate,
        @DateTimeFormat(iso = DATE_TIME) LocalDateTime applyEndDate,
        @Size(max = 50) String applyMethod,
        @Size(max = 20) String status,
        Boolean isCorrection,
        @Positive Long originalNoticeId,
        @Size(max = 5) String uppAisTpCd,
        @Size(max = 5) String aisTpCd,
        @Size(max = 5) String splInfTpCd,
        @Size(max = 5) String ccrCnntSysDsCd
) {}
