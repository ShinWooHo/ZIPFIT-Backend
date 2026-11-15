-- 기존 DB에서 실행한다. 신규 DB는 db/init의 스키마에 같은 타입이 정의되어 있다.
-- 기존 이름을 유지하고, BOOLEAN으로 표현할 수 없었던 UNKNOWN을 저장할 수 있게 한다.
ALTER TABLE user_profile
    MODIFY COLUMN homeless_self_yn VARCHAR(7) NULL COMMENT '본인 무주택 응답 코드(TRUE/FALSE/UNKNOWN)',
    MODIFY COLUMN homeless_household_yn VARCHAR(7) NULL COMMENT '본인을 포함한 가구의 무주택 응답 코드(TRUE/FALSE/UNKNOWN)';

-- 타입 변경으로 생긴 문자열 '1'과 '0'만 새 코드로 바꾼다.
-- 미입력(NULL)과 직접 선택한 모름(UNKNOWN)은 구분한다.
UPDATE user_profile
SET homeless_self_yn = CASE homeless_self_yn
        WHEN '1' THEN 'TRUE'
        WHEN '0' THEN 'FALSE'
        ELSE homeless_self_yn
    END,
    homeless_household_yn = CASE homeless_household_yn
        WHEN '1' THEN 'TRUE'
        WHEN '0' THEN 'FALSE'
        ELSE homeless_household_yn
    END
WHERE homeless_self_yn IN ('0', '1') OR homeless_household_yn IN ('0', '1');
