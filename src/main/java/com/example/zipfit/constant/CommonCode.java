package com.example.zipfit.constant;

/**
 * 공통 코드로 내려줄 enum이 지키는 약속
 * - code: DB와 API에서 쓰는 값 (enum이름 그대로, 예: SINGLE)
 * - label: 화면에 보이는 이름 (예: 미혼)
 * 새 목록을 공통 코드로 열려면 그 enum에 implements CommonCode를 붙이고 label만 만들면 됨
 */
public interface CommonCode {

    /**
     * 화면에 보이는 라벨
     * @return
     */
    String getLabel();

    /**
     * DB·API에서 쓰는 코드. enum 이름을 그대로 씀
     */
    default String getCode() {
        return ((Enum<?>) this).name();
    }
}
