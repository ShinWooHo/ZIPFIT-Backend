package com.example.zipfit.dto.user;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;
import com.example.zipfit.entity.enums.HousingAnswer;
import com.example.zipfit.entity.enums.Occupation;

/** 저장 요청과 재조회 응답에서 사용하는 회원 기본 정보. */
public record ProfileData(
        @NotNull(message = "생년월일을 입력해 주세요.") @PastOrPresent(message = "생년월일은 미래 날짜일 수 없습니다.") LocalDate birthDate,
        @NotEmpty(message = "학업·직업 상태를 선택해 주세요.") @Size(max = 3, message = "학업·직업 상태는 최대 3개까지 선택할 수 있습니다.") List<@NotNull Occupation> occupationGroups,
        @NotNull HousingAnswer homelessSelf,
        @NotNull HousingAnswer homelessHousehold,
        @NotNull @Min(1) @Max(127) Integer householdSize,
        @NotNull @PositiveOrZero Long monthlyIncome,
        @NotNull Long totalAssetsSelf,
        @NotNull Long totalAssetsHousehold,
        @NotNull @PositiveOrZero Long carValueSelf,
        @NotNull @PositiveOrZero Long carValueHousehold
) {
}
