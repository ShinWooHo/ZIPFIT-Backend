package com.example.zipfit.domain;

import com.example.zipfit.constant.HousingAnswer;
import com.example.zipfit.constant.Occupation;
import com.example.zipfit.dto.user.ProfileDataDto;
import com.example.zipfit.util.OccupationListConverter;
import com.example.zipfit.util.ProfileCryptoConverter;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "user_profile")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserProfile {

    /**
     * 회원 번호
     */
    @Id
    @Column(name = "user_id")
    private Long userId;

    /**
     * 생년월일
     */
    @Column(name = "birth_date")
    private LocalDate birthDate;

    /**
     * 학업·직업 계층 (JSON 칸에 ["STUDENT"] 모양으로 저장)
     */
    @Convert(converter = OccupationListConverter.class)
    @Column(name = "occupation_groups")
    private List<Occupation> occupationGroups;

    @Enumerated(EnumType.STRING)
    @Column(name = "homeless_self_yn", length = 7)
    private HousingAnswer homelessSelf;

    @Enumerated(EnumType.STRING)
    @Column(name = "homeless_household_yn", length = 7)
    private HousingAnswer homelessHousehold;

    /** 가구원 수 */
    @Column(name = "household_size")
    private Integer householdSize;

    /** 본인 월소득 (만원, 암호화) */
    @Convert(converter = ProfileCryptoConverter.class)
    @Column(name = "monthly_income")
    private Long monthlyIncome;

    /** 총자산 본인 명의 (만원, 암호화) */
    @Convert(converter = ProfileCryptoConverter.class)
    @Column(name = "total_assets_self")
    private Long totalAssetsSelf;

    /** 총자산 세대 합산 (만원, 암호화) */
    @Convert(converter = ProfileCryptoConverter.class)
    @Column(name = "total_assets_household")
    private Long totalAssetsHousehold;

    /** 자동차 가액 본인 명의 (만원, 암호화) */
    @Convert(converter = ProfileCryptoConverter.class)
    @Column(name = "car_value_self")
    private Long carValueSelf;

    /** 자동차 가액 세대 합산 (만원, 암호화) */
    @Convert(converter = ProfileCryptoConverter.class)
    @Column(name = "car_value_household")
    private Long carValueHousehold;

    /** 마지막으로 저장한 시각 */
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /**
     * 처음 저장할 때 만들기
     */
    public static UserProfile create(Long userId, ProfileDataDto data) {
        UserProfile profile = new UserProfile();
        profile.userId = userId;
        profile.update(data);
        return profile;
    }

    /**
     * 8개 통째로 덮어쓰기 (화면에서 '저장' 한 번 )
     */
    public void update(ProfileDataDto data) {
        this.birthDate = data.birthDate();
        this.occupationGroups = data.occupationGroups();
        this.homelessSelf = data.homelessSelf();
        this.homelessHousehold = data.homelessHousehold();
        this.householdSize = data.householdSize();
        this.monthlyIncome = data.monthlyIncome();
        this.totalAssetsSelf = data.totalAssetsSelf();
        this.totalAssetsHousehold = data.totalAssetsHousehold();
        this.carValueSelf = data.carValueSelf();
        this.carValueHousehold = data.carValueHousehold();
        this.updatedAt = LocalDateTime.now();
    }



}
