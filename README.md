# ZIPFIT---TEAMPROJECT

## 15번 전체 공고 판정 결과 조회

로그인한 사용자가 `GET /judgments`를 호출하면 공통 응답의 `data`에 공고 번호 내림차순으로 결과가 들어갑니다.
각 항목은 `noticeId`, `title`, `status`를 반환합니다.

| status | 화면 표시 |
| --- | --- |
| ELIGIBLE | 신청 가능 |
| NEEDS_REVIEW | 확인 필요 |
| INELIGIBLE | 신청 불가 |

15번은 요청마다 가입 후 입력한 기본 정보 8개로 판정합니다. 16번에서 추가 답변을 반영한 결과는 공고 상세 화면에서 사용합니다.
기본 판정에 사용하는 규칙 코드 매핑은 `db/init/ZIPFIT - Schema.sql`의 `rule_field` 등록 구문에 있습니다.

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

숫자는 `value_num`에 저장하며 상한과 하한을 포함해 비교합니다. 선택 코드는 `value_text`에 저장합니다.
순위·가산·가구원 수별 조건·소득 기준표 참조는 이 기본 판정의 비교 범위 밖입니다.

## 17번 공고별 판정 근거 설명

로그인 후 `POST /notices/{noticeId}/judgment/explanation`을 호출합니다.
본문에는 16번에 보낸 것과 같은 `answers` 객체를 넣습니다. 추가 답변 없이 설명을 요청할 때는 `{"answers": {}}`를 보냅니다.

서버는 현재 회원 기본정보와 공고 조건을 16번과 같은 규칙 엔진으로 평가합니다. Claude에는 공고 기준과 조건별 평가 결과를 전달해 한국어 설명을 생성합니다.
공통 응답의 `data`에 `noticeId`, `status`, `reviewReason`, `explanation`이 들어갑니다. 화면에는 응답의 `status`와 `explanation`을 함께 표시합니다.

서버 환경 변수 `ANTHROPIC_API_KEY`와 `ANTHROPIC_EXPLANATION_MODEL`에 Claude API 키와 사용할 Haiku 모델 ID를 설정합니다.
설정이 없거나 설명 생성 요청에 실패하면 HTTP 503과 `JUDGMENT_EXPLANATION_UNAVAILABLE`을 반환합니다.
