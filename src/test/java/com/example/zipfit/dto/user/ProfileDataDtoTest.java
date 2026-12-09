package com.example.zipfit.dto.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.example.zipfit.constant.HousingAnswer;
import com.example.zipfit.constant.Occupation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 내 추가 정보: 본인 값과 세대 값이 서로 맞는지 검사
 */
class ProfileDataDtoTest {

    private static Validator validator;

    @BeforeAll
    static void setUp() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    // 나머지 칸은 모두 올바른 값으로 두고, 확인할 값만 바꿔서 만든다
    private static ProfileDataDto profile(int householdSize, HousingAnswer homelessSelf, HousingAnswer homelessHousehold,
                                          Long assetsSelf, Long assetsHousehold, Long carSelf, Long carHousehold) {
        return new ProfileDataDto(LocalDate.of(2001, 5, 1), List.of(Occupation.STUDENT),
                homelessSelf, homelessHousehold, householdSize, 1_500_000L,
                assetsSelf, assetsHousehold, carSelf, carHousehold);
    }

    // 걸린 검사 이름 목록 (예: totalAssetsConsistent)
    private static Set<String> failed(ProfileDataDto dto) {
        return validator.validate(dto).stream()
                .map(v -> v.getPropertyPath().toString())
                .collect(Collectors.toSet());
    }

    @Test
    void 일인_가구에서_본인과_세대_값이_같으면_통과한다() {
        assertTrue(failed(profile(1, HousingAnswer.TRUE, HousingAnswer.TRUE,
                10_000_000L, 10_000_000L, 0L, 0L)).isEmpty());
    }

    @Test
    void 일인_가구인데_세대_총자산이_본인보다_크면_막는다() {
        assertEquals(Set.of("totalAssetsConsistent"), failed(profile(1, HousingAnswer.TRUE, HousingAnswer.TRUE,
                10_000_000L, 20_000_000L, 0L, 0L)));
    }

    @Test
    void 일인_가구인데_세대_총자산이_본인보다_작아도_막는다() {
        assertEquals(Set.of("totalAssetsConsistent"), failed(profile(1, HousingAnswer.TRUE, HousingAnswer.TRUE,
                10_000_000L, 5_000_000L, 0L, 0L)));
    }

    @Test
    void 여러_명인데_세대_총자산이_본인보다_작으면_막는다() {
        assertEquals(Set.of("totalAssetsConsistent"), failed(profile(3, HousingAnswer.TRUE, HousingAnswer.TRUE,
                10_000_000L, 5_000_000L, 0L, 0L)));
    }

    @Test
    void 여러_명이면_세대_총자산이_본인보다_크거나_같아도_된다() {
        assertTrue(failed(profile(3, HousingAnswer.TRUE, HousingAnswer.TRUE,
                10_000_000L, 30_000_000L, 0L, 0L)).isEmpty());
        assertTrue(failed(profile(2, HousingAnswer.TRUE, HousingAnswer.TRUE,
                10_000_000L, 10_000_000L, 0L, 0L)).isEmpty());
    }

    @Test
    void 세대_합산이_모름이면_비교하지_않는다() {
        assertTrue(failed(profile(1, HousingAnswer.TRUE, HousingAnswer.TRUE,
                10_000_000L, null, 0L, null)).isEmpty());
    }

    @Test
    void 자동차_가액도_같은_규칙으로_막는다() {
        assertEquals(Set.of("carValueConsistent"), failed(profile(2, HousingAnswer.TRUE, HousingAnswer.TRUE,
                10_000_000L, 10_000_000L, 20_000_000L, 5_000_000L)));
        assertEquals(Set.of("carValueConsistent"), failed(profile(1, HousingAnswer.TRUE, HousingAnswer.TRUE,
                10_000_000L, 10_000_000L, 0L, 5_000_000L)));
        assertEquals(Set.of("carValueConsistent"), failed(profile(1, HousingAnswer.TRUE, HousingAnswer.TRUE,
                10_000_000L, 10_000_000L, 5_000_000L, 0L)));
    }

    @Test
    void 본인이_집이_있는데_가구원_모두_무주택이라고_하면_막는다() {
        assertEquals(Set.of("homelessConsistent"), failed(profile(3, HousingAnswer.FALSE, HousingAnswer.TRUE,
                10_000_000L, 10_000_000L, 0L, 0L)));
    }

    @Test
    void 일인_가구인데_본인과_가구원_무주택_답이_다르면_막는다() {
        assertEquals(Set.of("homelessConsistent"), failed(profile(1, HousingAnswer.TRUE, HousingAnswer.FALSE,
                10_000_000L, 10_000_000L, 0L, 0L)));
    }

    @Test
    void 여러_명이면_본인은_무주택이고_다른_가구원이_집이_있어도_된다() {
        assertTrue(failed(profile(3, HousingAnswer.TRUE, HousingAnswer.FALSE,
                10_000_000L, 10_000_000L, 0L, 0L)).isEmpty());
    }

    @Test
    void 가구원_무주택이_모름이면_비교하지_않는다() {
        assertTrue(failed(profile(1, HousingAnswer.TRUE, HousingAnswer.UNKNOWN,
                10_000_000L, 10_000_000L, 0L, 0L)).isEmpty());
    }
}