# 22번 추천 메일 실행과 Postman 테스트

2026년 11월 23일 기준. 추천 메일은 한국 시간 기준 회원당 **하루 최대 3통** 발송한다. 테스트 API로 메일의 세 가지 양식을 확인하고, 자동 배치에서는 DB의 실제 판정과 발송 이력을 검증한다.

## 실행 흐름

1. `mail` 프로필에서 스케줄에 따라 추천 메일 배치를 실행한다.
2. 추천 알림에 동의하고 이메일 채널을 사용하는 회원을 조회한다. 마감 공고를 제외하고 관심 지역과 공급 유형을 적용한다. 관심 조건을 등록하지 않은 회원은 전체 지역과 유형에서 판정한다.
3. `GET /judgments`와 같은 기본 판정 로직으로 공고를 분류한다. `ELIGIBLE`은 **신청 가능**, `NEEDS_REVIEW`는 **확인 필요**로 보여 주고, `INELIGIBLE`은 발송 대상에서 제외한다.
4. 처음에는 추천 목록 전체를 한 통에 담는다. 이후에는 새 추천과 **확인 필요 → 신청 가능**으로 바뀐 공고를 묶는다. 아직 신청 가능한 공고는 마지막 안내일 기준 7일 뒤 **다시 확인할 공고**로 한 차례 안내한다. 같은 배치에 변경 공고와 리마인드 공고가 있으면 한 통에 넣는다.
5. 발송할 공고가 없거나 한국 시간 기준 오늘 3통을 이미 보냈다면 건너뛴다. 발송 결과와 공고별 안내 이력은 기존 `notification_log`에 기록한다.

## IntelliJ 실행 설정

| 설정 | 입력값 |
|---|---|
| Postman 양식 테스트 프로필 | `dev` |
| 실제 자동 배치 테스트 프로필 | `dev,mail` |
| `ZIPFIT_MAIL_USERNAME` | 네이버 SMTP 발신 계정 |
| `ZIPFIT_MAIL_PASSWORD` | 발신 계정의 애플리케이션 비밀번호 |
| `ZIPFIT_FRONTEND_URL` | 로컬 테스트는 `http://localhost:5173` |
| `ZIPFIT_RECOMMENDATION_CRON` | 빠른 테스트는 `*/10 * * * * *`, 기본 실행은 `0 0 * * * *` |

**Run → Edit Configurations → ZipfitApplication**에서 활성 프로필과 환경변수를 지정하고 백엔드를 재시작한다. `.env`를 쓰는 환경에서는 실행 설정이 그 파일을 불러오는지 확인한다. `*/10 * * * * *`는 매 10초, `0 0 * * * *`는 매시 정각에 실행한다. 7일 리마인드 기준은 두 설정 모두 동일하다.

## Postman으로 메일 양식 확인

1. `POST http://localhost:8080/auth/login`에 테스트 계정으로 로그인하고 응답의 `data.accessToken`을 받는다. 이후 요청에는 **Authorization → Bearer Token**을 사용한다.
2. 필요하면 `PUT http://localhost:8080/users/me/notification-setting`에 JSON `{"recommendYn":true}`를 보내 추천 알림에 동의한다.
3. 아래 요청에 **Body → none**을 설정한다. `scenario`의 값을 바꿔 세 번 보낸다.

```text
POST http://localhost:8080/users/me/notification-settings/recommendation/test-email?scenario=FIRST&count=6
```

| `scenario` | 받은 메일에서 확인할 항목 |
|---|---|
| `FIRST` | 신청 가능과 확인 필요 목록이 한 통 안에서 구분됨 |
| `CHANGE` | 신규 추천과 `확인 필요 → 신청 가능` 표시가 함께 나옴 |
| `REMINDER` | 7일을 지난 신청 가능 공고가 `다시 확인할 공고`에 나옴 |

`200 OK`와 `RECOMMENDATION_TEST_MAIL_ACCEPTED`는 SMTP가 메일을 접수했다는 뜻이다. 실제 수신 여부와 링크 이동은 받은편지함에서 확인한다. 개발용 API는 최근 DB 공고의 제목과 번호를 사용하며, 시나리오에 필요한 판정과 이력을 가상으로 만든다. 실제 배치의 발송 한도에는 포함되지 않는다.

## 실제 자동 배치 검증

테스트 계정 외에 추천 알림을 켠 회원이 있는지 먼저 확인한다. 아래 재현은 로컬 테스트 DB의 가상 규칙과 테스트 계정으로 진행한다. 실제 배치는 Postman 발송 요청 없이 서버에서 실행된다.

1. Postman에서 `GET http://localhost:8080/judgments`를 호출한다. 오늘 첫 발송에 사용한 예시에서는 2번이 `ELIGIBLE`, 1번과 4~6번이 `NEEDS_REVIEW`, 3번이 `INELIGIBLE`이었다. 백엔드를 실행하고 새 메일 한 통에 2번과 1·4~6번만 들어오는지 확인한다.
2. 로컬 테스트 DB에서 이전에 `NEEDS_REVIEW`로 보낸 공고의 규칙을 바꾸고, 같은 계정으로 `GET /judgments`를 다시 호출해 `ELIGIBLE`이 되었는지 확인한다. 다음 배치 메일에는 바뀐 공고만 들어가야 한다. 오늘은 1번과 6번이 같은 메일에 포함됐다.
3. 변경 알림을 받은 공고의 `REC_ELIGIBLE` 발송 시각을 테스트용으로 7일 전으로 옮긴다. 다음 배치에서 해당 공고만 **다시 확인할 공고**에 들어가고 `REC_REMINDER`가 기록되는지 확인한다.
4. 같은 판정과 이력으로 배치를 한 번 더 기다린다. 새 추천·상태 변경·리마인드가 없다면 추가로 발송되지 않는다. 하루 3통 제한은 새로운 발송 대상이 생겨도 오늘 `REC_EMAIL_DIGEST`의 성공 기록이 이미 3건이면 네 번째 메일이 생기지 않는지 확인한다.

### 로컬 테스트용 판정 변경 SQL

6번에 기존 가상 규칙 `QA_SH_DISTRICT_MONTHS_MIN`이 붙어 있는 경우의 예시다. 기존 값을 먼저 기록해 두고, 테스트가 끝나면 복구한다. `내_테스트_이메일`은 테스트 계정 이메일로 바꾼다.

```sql
SELECT rule_id, field_code, value_num, value_text
FROM eligibility_rule
WHERE notice_id = 6 AND field_code = 'QA_SH_DISTRICT_MONTHS_MIN';

UPDATE eligibility_rule r
JOIN users u ON u.email = '내_테스트_이메일'
SET r.field_code = 'MARITAL_STATUS_EQ',
    r.value_num = NULL,
    r.value_text = u.marital_status
WHERE r.notice_id = 6
  AND r.field_code = 'QA_SH_DISTRICT_MONTHS_MIN';
```

`MARITAL_STATUS_EQ`가 `rule_field`에 있어야 외래 키 오류 없이 실행된다. 위 변경은 6번의 가상 추가 질문 규칙을 테스트 계정과 일치하는 기본 판정 조건으로 잠시 교체한다.

### 7일 리마인드 재현 SQL

6번이 이미 `REC_ELIGIBLE / SENT`로 기록됐고 `REC_REMINDER` 기록이 없는 경우에 실행한다. 첫 안내와 변경 안내를 각각 한 통씩 받았다면 리마인드는 당일 세 번째 메일로 확인할 수 있다.

```sql
UPDATE notification_log l
JOIN users u ON u.user_id = l.user_id
SET l.sent_at = NOW() - INTERVAL 7 DAY
WHERE u.email = '내_테스트_이메일'
  AND l.notice_id = 6
  AND l.noti_type = 'REC_ELIGIBLE'
  AND l.status = 'SENT';
```

### 발송 이력 조회 SQL

```sql
SELECT l.noti_id, l.notice_id, l.noti_type, l.status, l.sent_at
FROM notification_log l
JOIN users u ON u.user_id = l.user_id
WHERE u.email = '내_테스트_이메일'
  AND l.noti_type IN (
      'REC_EMAIL_DIGEST', 'REC_ELIGIBLE', 'REC_NEEDS_REVIEW', 'REC_REMINDER'
  )
ORDER BY l.noti_id DESC;
```

`REC_EMAIL_DIGEST`는 요약 메일 한 통의 기록이고, 나머지는 공고별 안내 이력이다. `SENT`는 SMTP 접수 성공이다. `FAILED` 또는 `SENDING` 상태가 남았으면 IntelliJ 콘솔의 추천 메일 오류를 확인한다. 오늘 `REC_EMAIL_DIGEST / SENT`가 3건이면 다음 날까지 발송을 건너뛴다.

## 자주 확인한 질문

| 질문 | 답변 |
|---|---|
| `count=6`은 공고 ID인가? | 테스트 API가 가져올 최대 공고 건수다. 공고 링크에 붙는 `/notices/6`의 `6`은 별개의 고유 ID다. |
| 실제 배치에서 `count`를 어떻게 넘기나? | 배치가 회원별 판정과 발송 이력으로 목록을 만든다. 목록 건수는 메일 제목에 반영된다. |
| 추가 질문에 답하면 메일 판정이 바뀌나? | 추천 메일은 15번 `GET /judgments`와 같은 기본 판정을 쓴다. 16번 최종 판정의 요청 본문에 넣은 답변은 메일에 반영되지 않는다. |
| 실제 SH 공고가 `PENDING`이면 어떻게 되나? | 기본 판정에서 `NEEDS_REVIEW`가 된다. 신청 가능·불가까지 재현하려면 승인 상태와 비교 가능한 검증 규칙이 필요하다. |
| 메일의 링크가 어디로 가나? | HTML 본문의 **공고 상세 보기**를 누르면 `ZIPFIT_FRONTEND_URL/notices/{noticeId}`로 이동한다. 로컬 주소는 같은 PC에서 프론트가 실행 중일 때 열 수 있다. |
| Postman 메일만 오고 자동 메일이 안 오면? | IntelliJ 콘솔에서 `mail` 프로필 활성화 여부를 본 뒤, 추천 동의, 프론트 주소, SMTP 설정, 발송 대상 공고, 오늘 성공 발송 건수를 확인한다. |
| 새 배치 테이블이 필요한가? | 기존 `notification_log`를 사용한다. |

테스트가 끝나면 10초 cron을 제거해 기본값인 매시 정각으로 돌리고, 임시로 바꾼 공고 규칙을 복구한다.
