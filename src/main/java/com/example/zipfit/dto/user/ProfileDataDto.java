package com.example.zipfit.dto.user;

import com.example.zipfit.domain.UserProfile;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;
import com.example.zipfit.constant.HousingAnswer;
import com.example.zipfit.constant.Occupation;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.example.zipfit.validation.MinDate;

/** 저장 요청과 재조회 응답에서 사용하는 회원 기본 정보. */
public record ProfileDataDto(
        @NotNull(message = "생년월일을 입력해 주세요.")
        @PastOrPresent(message = "생년월일은 미래 날짜일 수 없습니다.")
        @MinDate(message = "생년월일을 다시 확인해 주세요.")
        LocalDate birthDate,

        @NotEmpty(message = "학업·직업 상태를 선택해 주세요.")
        @Size(max = 3, message = "학업·직업 상태는 최대 3개까지 선택할 수 있습니다.")
        List<@NotNull Occupation> occupationGroups,

        @NotNull(message = "본인 무주택 여부를 선택해 주세요.")
        HousingAnswer homelessSelf,

        @NotNull(message = "가구원 무주택 여부를 선택해 주세요.")
        HousingAnswer homelessHousehold,

        @NotNull(message = "가구원 수를 입력해 주세요.")
        @Min(value = 1, message = "가구원 수는 1명 이상이어야 합니다.")
        @Max(value = 127, message = "가구원 수를 다시 확인해 주세요.")
        Integer householdSize,

        @NotNull(message = "월소득을 입력해 주세요.")
        @PositiveOrZero(message = "월소득은 0 이상이어야 합니다.")
        Long monthlyIncome,

        @NotNull(message = "총자산(본인 명의)을 입력해 주세요.")
        Long totalAssetsSelf,
        Long totalAssetsHousehold,

        @NotNull(message = "자동차 가액(본인 명의)을 입력해 주세요.")
        @PositiveOrZero(message = "자동차 가액은 0 이상이어야 합니다.")
        Long carValueSelf,

        @PositiveOrZero(message = "자동차 가액은 0 이상이어야 합니다.")
        Long carValueHousehold
) {
    // '해당없음'은 다른 직업 상태와 동시에 선택할 수 없다.
    @JsonIgnore
    @AssertTrue(message = "학업·직업 상태에서 '해당없음'은 단독으로 선택해 주세요.")
    public boolean isOccupationSelectionValid() {
        return occupationGroups == null
                || occupationGroups.size() <= 1
                || !occupationGroups.contains(Occupation.NONE);
    }

    // 세대 합산에는 본인 몫이 들어가서 본인보다 작을 수 없다. 1인 가구면 본인과 같아야 한다. '모름'(null)은 비교하지 않는다.
    // (세대 값이 본인보다 작게 들어오면 '세대 자산 상한' 조건이 작은 값으로 비교돼 원래 불가인 사람이 '신청 가능'이 될 수 있어서)
    @JsonIgnore
    @AssertTrue(message = "세대 합산 총자산을 다시 확인해 주세요. 본인 몫이 들어가서 본인보다 작을 수 없고, 1인 가구면 본인과 같아야 합니다.")
    public boolean isTotalAssetsConsistent() {
        return isHouseholdAmountConsistent(totalAssetsSelf, totalAssetsHousehold);
    }

    // 자동차 가액도 총자산과 같은 규칙
    @JsonIgnore
    @AssertTrue(message = "세대 합산 자동차 가액을 다시 확인해 주세요. 본인 몫이 들어가서 본인보다 작을 수 없고, 1인 가구면 본인과 같아야 합니다.")
    public boolean isCarValueConsistent() {
        return isHouseholdAmountConsistent(carValueSelf, carValueHousehold);
    }

    // 가구원 무주택은 '본인 포함 모두 무주택'이라, 본인이 집이 있으면 '예'가 될 수 없다. 1인 가구면 본인 답과 같아야 한다. '모름'은 비교하지 않는다.
    @JsonIgnore
    @AssertTrue(message = "가구원 무주택 여부를 다시 확인해 주세요. 본인이 집이 있으면 '예'를 고를 수 없고, 1인 가구면 본인과 같아야 합니다.")
    public boolean isHomelessConsistent() {
        if (homelessSelf == null || homelessHousehold == null
                || homelessSelf == HousingAnswer.UNKNOWN || homelessHousehold == HousingAnswer.UNKNOWN) {
            return true;
        }
        if (homelessSelf == HousingAnswer.FALSE && homelessHousehold == HousingAnswer.TRUE) {
            return false;
        }
        return !isSinglePerson() || homelessSelf == homelessHousehold;
    }

    // 본인 값과 세대 합산 값 비교 (둘 중 하나라도 없으면 다른 검사에 맡긴다)
    private boolean isHouseholdAmountConsistent(Long self, Long household) {
        if (self == null || household == null) {
            return true;
        }
        return isSinglePerson() ? household.longValue() == self.longValue() : household >= self;
    }

    private boolean isSinglePerson() {
        return householdSize != null && householdSize == 1;
    }

    /**
     * DB에 저장된 추가 정보 -> 응답 모양으로 바꾸기 (조회 API에서 사용)
     * 암호화된 금액은 엔티티에서 읽을 때 이미 풀려 있음
     */
    public static ProfileDataDto from(UserProfile profile) {
        return new ProfileDataDto(
                profile.getBirthDate(),
                profile.getOccupationGroups(),
                profile.getHomelessSelf(),
                profile.getHomelessHousehold(),
                profile.getHouseholdSize(),
                profile.getMonthlyIncome(),
                profile.getTotalAssetsSelf(),
                profile.getTotalAssetsHousehold(),
                profile.getCarValueSelf(),
                profile.getCarValueHousehold()
        );
    }
}
