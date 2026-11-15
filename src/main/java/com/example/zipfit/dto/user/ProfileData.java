package com.example.zipfit.dto.user;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;
<<<<<<< HEAD:src/main/java/com/example/zipfit/dto/user/ProfileData.java
import com.example.zipfit.entity.enums.HousingAnswer;
import com.example.zipfit.entity.enums.Occupation;
=======
import com.example.zipfit.constant.HousingAnswer;
import com.example.zipfit.constant.Occupation;
import com.fasterxml.jackson.annotation.JsonIgnore;
>>>>>>> 430c96c (feat: 기본 입력 항목 조회 직업 및 무주택여부 필드 수정):src/main/java/com/example/zipfit/dto/user/ProfileDataDto.java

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
    // 개별 코드가 유효해도 '해당 없음'에 다른 항목을 함께 고르면 답변의 의미가 충돌한다.
    // 누락과 빈 목록은 occupationGroups의 @NotEmpty가 처리한다.
    @JsonIgnore
    @AssertTrue(message = "학업·직업 상태에서 '해당 없음'은 단독으로 선택해 주세요.")
    public boolean isOccupationSelectionValid() {
        return occupationGroups == null || occupationGroups.size() <= 1
                || !occupationGroups.contains(Occupation.NONE);
    }
}
