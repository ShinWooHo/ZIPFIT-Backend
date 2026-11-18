# ZIPFIT---TEAMPROJECT

## 15번 전체 공고 판정 결과 조회

로그인한 사용자가 `GET /judgments`를 호출하면 공통 응답의 `data`에 공고 번호 내림차순으로 결과가 들어갑니다.
각 항목은 `noticeId`, `title`, `status`, `finalResult`를 반환합니다.

| status | 화면 표시 |
| --- | --- |
| ELIGIBLE | 신청 가능 |
| NEEDS_REVIEW | 확인 필요 |
| INELIGIBLE | 신청 불가 |

`finalResult`는 현재 프로필과 규칙 버전이 모두 일치하는 최종 판정을 사용했을 때만 `true`입니다.
기존 DB에는 `db/init/ZIPFIT - Schema.sql`의 기존 DB 갱신 구간을 적용합니다.
16번에서 결과를 저장할 때는 판정에 사용한 스냅샷의 `JudgmentRepository.findProfileVersion`과
`JudgmentService.rulesVersion`으로 버전을 계산하고 `notice_judgment`의 사용자·공고 키로 최신 값을 갱신합니다.

기본 판정은 추출 상태가 `APPROVED`인 공고의 검증된 `VALUE` 규칙을 비교합니다.
공통 조건은 모두 충족해야 하고, 대상 계층이 여러 개면 어느 한 계층의 조건을 모두 충족하면 됩니다.
추가 답변이 필요한 조건, 지원 범위 밖의 규칙, 누락된 값은 조건 수준에서 확인 필요로 처리합니다.

| eligibility_rule.field_code | rule_field.input_code | 비교값 |
| --- | --- | --- |
| AGE_MIN, AGE_MAX | BIRTH_DATE | 모집공고일 기준 만 나이 |
| HOUSEHOLD_SIZE_MIN, HOUSEHOLD_SIZE_MAX | HOUSEHOLD_SIZE | 인원 수 |
| MONTHLY_INCOME_MAX | MONTHLY_INCOME | 본인 월소득 상한, 만원 |
| TOTAL_ASSETS_SELF_MAX, TOTAL_ASSETS_HOUSEHOLD_MAX | TOTAL_ASSETS | 본인·세대 총자산 상한, 만원 |
| CAR_VALUE_SELF_MAX, CAR_VALUE_HOUSEHOLD_MAX | CAR_VALUE | 본인·세대 자동차 가액 상한, 만원 |
| HOMELESS_SELF_EQ, HOMELESS_HOUSEHOLD_EQ | HOMELESS_SELF, HOMELESS_HOUSEHOLD | 각각 TRUE 또는 FALSE |
| OCCUPATION_GROUP_EQ | OCCUPATION_GROUPS | Occupation 코드 |
| MARITAL_STATUS_EQ | NULL (users에서 조회) | MaritalStatus 코드 |

숫자는 `value_num`에 저장하며 상한과 하한을 포함해 비교합니다. 선택 코드는 `value_text`에 저장합니다.
순위·가산·가구원 수별 조건·소득 기준표 참조는 이 기본 판정의 비교 범위 밖입니다.
