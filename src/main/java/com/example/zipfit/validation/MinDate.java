package com.example.zipfit.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 날짜가 너무 옛날이면 막는 검사 (기본: 1900-01-01 이후만 통과)
 * 날짜 칸에 연도를 0022처럼 잘못 넣어도 저장되던 문제를 막으려고 만듦
 * 사용: @MinDate(message = "생년월일을 다시 확인해 주세요.") LocalDate birthDate
 * 빈 값(null)은 통과시킴. 필수 여부는 @NotNull이 따로 검사
 */
@Target({ElementType.FIELD,
ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = MinDateValidator.class)
public @interface MinDate {

    /**
     * 이 날짜부터 통과. 형식 "1900-01-01"
     */
    String value() default "1900-01-01";

    String message() default "날짜를 다시 확인해 주세요.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
