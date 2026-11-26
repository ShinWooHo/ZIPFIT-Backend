package com.example.zipfit.service;

import java.math.BigDecimal;

public class NoticeAmountConverter { // 공고문 금액을 원 단위로 바꿈
    public static BigDecimal toWon(BigDecimal number, String unit) {
        if (number == null || unit == null) return null;
        return switch (unit.strip()) {
            case "원" -> number;
            case "천원" -> number.multiply(BigDecimal.valueOf(1_000));
            case "만원" -> number.multiply(BigDecimal.valueOf(10_000));
            case "백만원" -> number.multiply(BigDecimal.valueOf(1_000_000));
            default -> null; // 모르는 단위는 저장하지 않고 확인 필요로
        };
    }
}