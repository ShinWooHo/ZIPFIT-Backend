package com.example.zipfit.entity.enums;

/**
 * 본인과 가구 전체에 공통으로 사용하는 무주택 응답 코드다.
 * HOMELESS_SELF는 본인만 확인하고, HOMELESS_HOUSEHOLD는 본인을 포함한 가구원 전원을 확인한다.
 * 1인 가구에서는 두 질문 모두 본인의 무주택 여부를 묻는다.
 * 주택 소유 여부를 확인하지 못해 결론을 낼 수 없으면 UNKNOWN을 선택할 수 있다.
 */
public enum HousingAnswer {

    // 예: 질문 대상이 모두 무주택인 것으로 확인했다.
    TRUE,

    // 아니오: 질문 대상 중 주택을 소유한 사람이 있는 것으로 확인했다.
    FALSE,

    // 모름: 질문 대상의 무주택 여부를 판단하는 데 필요한 정보가 부족하다.
    UNKNOWN
}
