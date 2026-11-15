
package com.example.zipfit.dto.user;

import com.example.zipfit.entity.enums.HousingAnswer;
import com.example.zipfit.entity.enums.Occupation;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.*;

import java.time.LocalDate;
import java.util.List;

/**
 * 저장 요청과 재조회 응답에서 사용하는 회원 기본 정보.
 * 월소득, 총자산, 자동차 가액은 모두 만원 단위의 정수다.
 * 예를 들어 월소득이 250만원이면 monthlyIncome에 250을 보낸다.
 */
public record ProfileData(
        @NotNull(message = "생년월일을 입력해 주세요.")
        @PastOrPresent(message = "생년월일은 미래 날짜일 수 없습니다.")
        LocalDate birthDate,

        @NotEmpty(message = "학업·직업 상태를 선택해 주세요.")
        @Size(max = 3, message = "학업·직업 상태는 최대 3개까지 선택할 수 있습니다.")
        List<@NotNull Occupation> occupationGroups,

        @NotNull HousingAnswer homelessSelf,
        @NotNull HousingAnswer homelessHousehold,

        @NotNull @Min(1) @Max(127) Integer householdSize,
        @NotNull @PositiveOrZero Long monthlyIncome,

        @NotNull Long totalAssetsSelf,
        @NotNull Long totalAssetsHousehold,

        @NotNull @PositiveOrZero Long carValueSelf,
        @NotNull @PositiveOrZero Long carValueHousehold
) {
    // '해당없음'은 다른 직업 상태와 동시에 선택할 수 없다.
    @JsonIgnore
    @AssertTrue(message = "학업·직업 상태에서 '해당없음'은 단독으로 선택해 주세요.")
    public boolean isOccupationSelectionValid() {
        return occupationGroups == null
                || occupationGroups.size() <= 1
                || !occupationGroups.contains(Occupation.NONE);
    }
}
