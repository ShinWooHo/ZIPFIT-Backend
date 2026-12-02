package com.example.zipfit.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.time.LocalDate;

/**
 * @MinDate가 붙은 날짜를 실제로 검사하는 클래스
 */
public class MinDateValidator implements ConstraintValidator<MinDate, LocalDate> {

    private LocalDate min;


    @Override
    public void initialize(MinDate annotation) {
        min = LocalDate.parse(annotation.value());
    }

    @Override
    public boolean isValid(LocalDate value, ConstraintValidatorContext context) {
        // 빈 값은 여기서 막지 않음 (@NotNull이 따로 검사)
        return value == null || !value.isBefore(min);
    }
}
