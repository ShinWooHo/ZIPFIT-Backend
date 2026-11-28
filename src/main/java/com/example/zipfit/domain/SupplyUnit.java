package com.example.zipfit.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/*
    공급정보 (supply_unit)
    lh 공급정보 api의 dsList01 한 줄 = 단지, 주택형 하나
 */

@Entity
@Table(name = "supply_unit")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // jpa용 빈 생성자
public class SupplyUnit {
    @Id // 공급번호(db가 넣음)

    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "supply_id")
    private Long id;

    // 이 공급정보가 속한 공고. N:1
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "notice_id")
    private Notice notice;

    //주택형
    @Column(name = "house_type", length = 200)
    private String houseType;

    //이번 공고에서 공급하는 호수
    @Column(name = "supply_count")
    private Integer supplyCount;

    //소재지 (임시)
    @Column(name = "location", length = 200)
    private String location;

    //단지면
    @Column(name = "sbd_lgo_nm", length = 100)
    private String complexName;

    @Builder
    private SupplyUnit(Notice notice, String houseType,
                       Integer supplyCount, String location, String complexName){
        this.notice = notice;
        this.houseType = houseType;
        this.supplyCount = supplyCount;
        this.location = location;
        this.complexName = complexName;
    }

    public void updateLocation(String location) {
        this.location = location;
    }
}