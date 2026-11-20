# 16번 공고별 최종 판정 Postman 테스트

로컬 테스트 공고 112번에서 청약통장 6회 이상 납입을 기준으로 신청 가능, 확인 필요, 신청 불가 응답을 모두 확인했다.

## 테스트 공고 준비

112번이 현재 DB에 있으면 그대로 사용한다. 스키마를 적용한 새 로컬 테스트 DB에서 재현하려면 아래 스크립트로 질문과 공고를 준비하고, 이후 예시의 112를 마지막에 출력된 번호로 바꾼다.
(A파트에서 LLM으로 추가 질문을 추출하여 가져왔다고 가정을 하여 쿼리로 넣어줌
LLM으로 추출하면 DB의 해당컬럼에 값이 들어옴)

A파트가 공고문에서 ‘청약통장 6회 이상 납입’ 조건을 추출하고 검수·저장한 상황을 재현하기 위해, 로컬 테스트 DB에 공고와 자격 규칙을 SQL로 등록했다. 13번은 이 규칙에 연결된 추가 질문을 반환하고, 16번은 제출한 납입 횟수를 저장된 기준값 6과 비교한다.

```sql
START TRANSACTION;

INSERT INTO input_field (input_code, label, input_type, is_basic, question_template, unit)
VALUES ('TEST_PAYMENT_COUNT', '청약통장 납입 횟수', 'NUMBER', FALSE, '청약통장에 몇 회 납입했나요?', '회')
ON DUPLICATE KEY UPDATE input_code = VALUES(input_code);

INSERT INTO rule_field (field_code, label, input_code)
VALUES ('TEST_FINAL_PAYMENT_COUNT_MIN', '테스트 납입 횟수 하한', 'TEST_PAYMENT_COUNT')
ON DUPLICATE KEY UPDATE input_code = VALUES(input_code);

INSERT INTO notice (title, notice_date, extract_status)
VALUES ('[테스트] 16번 청약통장 6회 이상', CURRENT_DATE, 'APPROVED');

SET @test_notice_id = LAST_INSERT_ID();

INSERT INTO eligibility_rule (notice_id, field_code, value_state, value_num, verified_yn)
VALUES (@test_notice_id, 'TEST_FINAL_PAYMENT_COUNT_MIN', 'VALUE', 6, TRUE);

COMMIT;

SELECT @test_notice_id AS notice_id;
```

DBeaver에서 전체를 스크립트로 실행한다. `LAST_INSERT_ID()`는 방금 만든 공고 번호를 가져온다. 마지막 `SELECT`는 그 값을 `notice_id`라는 열 이름으로 보여준다.

## 로그인과 질문 조회

1. 로컬 백엔드를 실행하고 `POST http://localhost:8080/auth/login`에 테스트 계정의 이메일과 비밀번호를 JSON으로 보내 응답의 `data.accessToken`을 복사한다.
2. `GET http://localhost:8080/notices/112/extra-questions`를 보낸다. Postman에서 **Authorization → Bearer Token**을 설정하고 **Body → none**을 사용한다.
3. 응답의 질문 코드가 `TEST_PAYMENT_COUNT`, 입력 형식이 `NUMBER`인지 확인한다.

## 판정 세 가지 확인

`POST http://localhost:8080/notices/112/judgment`로 요청한다. 같은 Bearer Token과 **Body → raw → JSON**을 사용한다. 아래 본문을 한 건씩 보내서 `data.status`를 확인한다.

| 시나리오                    | 요청 본문                              | 기대 결과                                                      |
| --------------------------- | -------------------------------------- | -------------------------------------------------------------- |
| 신청 가능 · 기준과 같은 6회 | `{"answers":{"TEST_PAYMENT_COUNT":6}}` | `ELIGIBLE`                                                     |
| 확인 필요 · 답변 없음       | `{"answers":{}}`                       | `NEEDS_REVIEW`, `reviewReason`은 `ADDITIONAL_ANSWERS_REQUIRED` |
| 신청 불가 · 기준 미달 5회   | `{"answers":{"TEST_PAYMENT_COUNT":5}}` | `INELIGIBLE`                                                   |

세 요청 모두 HTTP 200과 `FINAL_JUDGMENT_EVALUATED`가 기대 응답이다. 실제 캡처에서는 세 가지 판정과 112번 공고 번호를 확인했다. 신청 불가 캡처에는 응답만 보이므로 요청값 5회는 위 재현 절차의 입력값이다.

## 결과가 예상과 다를 때

| 응답                                                    | 확인할 내용                                                                                                      |
| ------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------- |
| `NOTICE_NOT_APPROVED`                                   | `notice.extract_status`가 `APPROVED`인지 확인한다. 29번은 `PENDING`이어서 이 응답을 확인했다.                    |
| `PROFILE_OR_RULES_UNAVAILABLE`                          | 규칙의 `value_state`, 기준값, `verified_yn`, 비교 코드와 필요한 기본정보를 확인한다.                             |
| `400 INVALID_INPUT`                                     | 본문이 `{}`인지, 13번에서 받은 코드와 값 형식을 사용했는지 확인한다. 답변이 없을 때는 `{"answers":{}}`를 보낸다. |
| `500 INTERNAL_ERROR`와 서버 로그의 `No static resource` | URL 끝이 `/judgment`이고 실행 중인 로컬 서버에 16번 POST 경로가 등록됐는지 확인한다.                             |

[실행 흐름](16-공고별-최종-판정.md) · [질문과 답변](16-공고별-최종-판정-FAQ.md)
