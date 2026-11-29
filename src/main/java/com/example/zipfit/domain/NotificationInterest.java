package com.example.zipfit.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 알림 관심 조건 (notification_interest 표)
 * 회원별 관심 지역과 관심 공급 유형을 하나의 테이블에 저장.
 * region 또는 supplyType 중 하나만 값이 있음 (nullable).
 */
@Entity
@Table(name = "notification_interest")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationInterest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "interest_id")
    private Long interestId;

    /** 회원 번호 */
    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** 관심 지역 (예: 서울, 경기, 부산 등; 공급 유형일 경우 null) */
    @Column(name = "region", length = 50)
    private String region;

    /** 관심 공급 유형 (예: 행복주택, 통합공공임대 등; 지역일 경우 null) */
    @Column(name = "supply_type", length = 40)
    private String supplyType;

    /**
     * 관심 지역 추가
     */
    public static NotificationInterest createRegion(Long userId, String region) {
        NotificationInterest interest = new NotificationInterest();
        interest.userId = userId;
        interest.region = region;
        interest.supplyType = null;
        return interest;
    }

    /**
     * 관심 공급 유형 추가
     */
    public static NotificationInterest createSupplyType(Long userId, String supplyType) {
        NotificationInterest interest = new NotificationInterest();
        interest.userId = userId;
        interest.region = null;
        interest.supplyType = supplyType;
        return interest;
    }
}
