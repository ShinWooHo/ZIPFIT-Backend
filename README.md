# 집핏(ZIPFIT) — 백엔드

청년·신혼부부가 LH·SH 임대 공고에 **신청할 수 있는지**를 **공고문 원문 근거와 함께** 알려 주는 웹서비스의 백엔드입니다.

- 공고문(PDF)에서 AI(Claude)가 자격 조건을 뽑고, 프로그램이 원문과 대조해 검증합니다.
- 판정은 AI가 아니라 **코드(규칙 엔진)** 가 합니다. 결과는 **충족 / 불충족 / 확인 필요** 세 가지이고, 조건마다 원문 근거 문장과 쪽수를 붙입니다.
- 모르는 값(미입력, '잘 모르겠어요')은 0으로 계산하지 않고 **확인 필요**로 둡니다.

**집핏의 강점**

1. **근거가 보이는 판정** — AI는 조건을 뽑고 설명만 하고, 신청 가능 여부는 규칙 코드가 정합니다. 같은 정보면 늘 같은 결과가 나오고, 조건마다 원문 문장·쪽수를 보여 줘 직접 대조할 수 있습니다.
2. **AI 실수를 줄이는 3단 검증** — AI가 뽑은 원문 문장이 공고문에 실제로 있는지, AI가 읽은 소득 기준으로 계산한 금액이 공고문 표와 맞는지 코드로 검사하고, 실패하면 Sonnet 재추출 → 관리자 검수로 넘깁니다. (2026-12-02 LH 공고 59건 재추출에서 모두 통과)
3. **순위까지 보는 추천** — 신청 가능한 공고 중 입주자 선정 순위(공고문의 1·2·3순위: 거주 지역, 청약통장 납입 횟수 등)가 높고 마감이 가까운 공고를 TOP 3로 이유와 함께 보여 줍니다. 순위 기준은 AI가 공고문에서 뽑고, 내 순위는 코드가 계산합니다(LH 공고).

> 프론트엔드 저장소: [ZIPFIT-Frontend](https://github.com/ShinWooHo/ZIPFIT-Frontend) · 이 README가 프로젝트 전체 소개를 겸합니다.
>
> 배포 주소: **https://zipfit.site** (AWS EC2 + Docker Compose, develop에 머지하면 GitHub Actions가 테스트 → 빌드 → 자동 배포)

---

## 목차

1. [주요 기능](#1-주요-기능)
2. [기술 스택](#2-기술-스택)
3. [실행 방법](#3-실행-방법)
4. [환경 변수](#4-환경-변수)
5. [프로젝트 구조](#5-프로젝트-구조)
6. [데이터베이스 (ERD)](#6-데이터베이스-erd)
7. [API 목록](#7-api-목록)
8. [판정 규칙](#8-판정-규칙)
9. [팀과 역할](#9-팀과-역할)
10. [개발 규칙](#10-개발-규칙)

---

## 1. 주요 기능

**전체 흐름**

1. **공고 수집** — LH는 공공데이터 API, SH는 주택임대 게시판에서 1시간마다 자동 수집
2. **조건 추출(AI) → 검증(프로그램)** — LH는 통과하면 공개(`APPROVED`), 실패하면 관리자 검수(`REVIEW_REQUIRED`). SH는 통과해도 관리자가 확인·승인한 뒤 공개
3. **판정(규칙 엔진)** — 회원 기본 정보 8개 + 공고별 추가 질문으로 조건마다 비교
4. **결과 안내** — 충족 / 불충족 / 확인 필요 + 원문 근거, AI 설명 · 챗봇, 선정 순위 · 신청현황, 추천 · 알림 메일

| 기능 | 설명 |
| --- | --- |
| 공고 수집 | LH 공공데이터 API(공고 목록·상세·공급정보)로 판정 대상 유형의 공고와 첨부 공고문(PDF)을 받습니다. 정정공고는 바로 앞 판과 이어 두고 가장 최신 판만 보여 줍니다. SH는 공개 API가 없어 주택임대 게시판을 읽어 모집공고 PDF를 받고, 같은 방식으로 조건과 접수 일정·공급정보 초안을 뽑은 뒤 관리자가 확인·승인하면 공개합니다(관리자 PDF 등록(11)은 예비). 공고문에서 인터넷 접수 마감 시각도 읽고, 목록은 마감 공고와 서비스가 다루지 않는 유형을 뺍니다. |
| 조건 추출 · 검증 | 공고문 PDF를 Claude Haiku에 보내 자격 조건을 JSON으로 뽑고, 실패하면 Sonnet으로 다시 뽑습니다. 프로그램이 근거 문장이 원문에 실제로 있는지, 소득 금액이 공고문 표와 맞는지 등을 검사해 통과한 공고만 판정에 씁니다. 소득은 기준 %만 뽑고 금액은 DB의 소득 기준표로 계산합니다. |
| 판정 | 가입 직후 저장한 기본 정보 8개로 전체 공고를 판정하고(14), 공고를 고르면 그 공고가 요구하는 추가 질문만 더 받아 최종 판정합니다(15). 추가 답변은 판정에만 쓰고 저장하지 않습니다. |
| 근거 설명 · 챗봇 | 판정 결과를 Claude가 쉬운 문장으로 풀어 줍니다(16). 공고에 대해 묻는 챗봇(17)도 있고, 답에는 물어본 항목(소득·자동차 등)의 확인 사이트 링크가 붙습니다. AI는 설명만 하고 판정하지 않습니다. |
| 관리자 검수 | 검수가 필요한 공고를 목록·상세로 보여 주고(22·23), 공고문 PDF를 옆에 띄워 보며(48) 조건을 고치거나 추가한 뒤(24·47) 승인합니다(25). 수정·승인 이력은 `review_log`에 남습니다. |
| 회원 · 인증 | 이메일 회원가입, JWT 로그인(액세스 30분 + 리프레시 14일, HttpOnly 쿠키, 재발급할 때마다 교체), 기본 정보 조회·수정(소득·자산·자동차 가액은 AES-GCM 암호화), 탈퇴 |
| 선정 순위 · 신청현황 | LH 공고문에서 입주자 선정 순위 기준(1·2·3순위: 거주 지역, 청약통장 납입 횟수 등)을 AI로 뽑아 두고(51), 사용자가 넣은 거주지·납입 횟수로 단지·주택형별 내 순위를 계산합니다(49, 저장하지 않음). LH 공지사항의 신청현황 글에서 신청자 수·경쟁률을 읽어 공고에 붙입니다(50·52, 예약 실행으로 1시간마다). |
| 추천 | 화면에서 신청 가능한 공고를 내 순위 → 마감 가까운 순으로 골라 TOP 3를 이유와 함께 보여 주고(프론트), 공고를 판정별(신청 가능·확인 필요·신청 불가)로 모아 볼 수 있습니다. |
| 알림 | 알림 설정과 관심 지역·유형을 저장하고, 정해진 주기마다 새 공고를 이메일로 보냅니다(40). 관심 조건이 없으면 새 공고를 모두 보냅니다. 추천 알림을 켠 회원에게는 기본 정보로 판정해 신청 가능·확인 필요인 공고를 마감이 가까운 순으로 골라 보내고(섹션별 6·3개, 나머지는 사이트 링크), 같은 공고는 다시 보내지 않습니다(21). |

판정 대상 공급 유형(8종): 행복주택, 행복주택(신혼희망), 통합공공임대, 통합공공임대(신혼희망), 장기전세, 매입임대, 전세임대, 국민임대

---

## 2. 기술 스택

| 구분 | 사용 |
| --- | --- |
| 언어 · 프레임워크 | Java 21, Spring Boot 4.1.2 (Web MVC, Security, Validation, Data JPA, Mail) |
| DB | MariaDB 12.2.2 (Docker), JPA + JdbcClient |
| 인증 | JWT (jjwt 0.13.0), BCrypt |
| AI | Claude API — 조건 추출 Haiku, 재추출 Sonnet, 판정 설명 · 챗봇 |
| 공고문 처리 | Apache PDFBox 3.0.8 (근거 문장 검증용 글자 추출) |
| 외부 연동 | 공공데이터포털 LH 분양임대공고 API 3종, SH 주택임대 게시판 · LH 공지사항(jsoup로 읽기), Gmail SMTP(알림 메일) |
| 배포 | AWS EC2 + Docker Compose(nginx · 백엔드 · DB), Cloudflare(도메인 · https), GitHub Actions(PR마다 테스트, develop 머지 시 자동 배포) |
| 빌드 · 도구 | Gradle, IntelliJ IDEA, Docker Desktop |

---

## 3. 실행 방법

### 준비물

- JDK 21, Docker Desktop, IntelliJ IDEA
- (선택) DBeaver — DB 표 확인용

### 1) DB 켜기 (Docker)

저장소 맨 위 폴더(`docker-compose.yml`이 있는 곳)에 `.env` 파일을 만들고 DB 값 4개를 넣습니다. 키 이름은 [4. 환경 변수](#4-환경-변수)를 보세요. `.env`는 커밋하지 않습니다(`.gitignore`에 있음).

```powershell
docker compose up -d
docker compose logs db --tail 30   # 끝에 'ready for connections'가 보이면 정상
```

- DB를 **처음 만들 때** `db/init/ZIPFIT - Schema.sql`이 자동으로 실행되어 표 21개와 기본 데이터(입력 항목, 조건 코드, 소득 기준표)가 들어갑니다.
- `docker compose down -v`는 DB 데이터를 **전부 지웁니다.** 꼭 필요할 때만 쓰세요.

### 2) 이미 만든 DB 갱신하기

스키마 파일은 DB를 새로 만들 때만 실행됩니다. 이미 DB가 있다면, 스키마 파일의 `-- 기존 DB 갱신 시작` 줄부터 파일 끝까지를 한 번 실행하세요. 이 부분은 여러 번 실행해도 안전합니다.

```powershell
# ZIPFIT-Backend 폴더 / PowerShell
$lines = Get-Content ".\db\init\ZIPFIT - Schema.sql" -Encoding UTF8
$start = ($lines | Select-String -SimpleMatch '기존 DB 갱신 시작: 이미' | Select-Object -First 1).LineNumber - 1
[System.IO.File]::WriteAllLines("$env:TEMP\db-update.sql", $lines[$start..($lines.Length - 1)], (New-Object System.Text.UTF8Encoding $false))
docker cp "$env:TEMP\db-update.sql" zipfit-db:/tmp/db-update.sql
docker exec zipfit-db sh -c 'MYSQL_PWD=$MARIADB_ROOT_PASSWORD mariadb -uroot $MARIADB_DATABASE < /tmp/db-update.sql'
Remove-Item "$env:TEMP\db-update.sql"
```

### 3) 백엔드 실행 (IntelliJ)

1. `ZIPFIT-Backend` 폴더를 열고 Gradle 로딩을 기다립니다.
2. Run → Edit Configurations → **+ → Spring Boot** (Application으로 만들면 환경 변수가 빠집니다)
   - Main class: `com.example.zipfit.ZipfitApplication`
   - Environment variables: [4. 환경 변수](#4-환경-변수)의 필수 값을 `이름=값;이름=값` 형태로 넣습니다.
3. 실행 후 로그에 `Started ZipfitApplication`이 보이면 됩니다.
4. 확인: <http://localhost:8080/api/health> → `{"status":"ok"}`

JWT 비밀키는 각자 만들어 씁니다(PowerShell):

```powershell
$b = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
```

`PROFILE_ENCRYPTION_KEY`도 같은 방법으로 만든 32바이트 Base64 값입니다.

### 4) 프론트와 함께 보기

[ZIPFIT-Frontend](https://github.com/ShinWooHo/ZIPFIT-Frontend)에서 `npm install` → `npm run dev` 후 <http://localhost:5173>. 프론트 개발 서버가 API 요청을 백엔드(8080)로 넘겨 줍니다.

API를 직접 호출해 보려면 IntelliJ에서 `http/notice.http`를 열어 실행할 수 있습니다.

---

## 4. 환경 변수

**값은 README와 깃허브 어디에도 적지 않습니다.** 팀원은 팀장에게 받거나 각자 만듭니다.
필요한 키 이름은 저장소의 `.env.example`에 모아 두었습니다. 복사해서 `.env`로 이름을 바꾸고 값을 채우면 백엔드가 실행 폴더의 `.env`를 읽습니다.

| 키 | 필수 | 용도 |
| --- | --- | --- |
| `DB_NAME` | 필수 | DB 이름 (Docker · 백엔드 공통) |
| `DB_USER` | 필수 | DB 계정 |
| `DB_PASSWORD` | 필수 | DB 계정 비밀번호 |
| `DB_ROOT_PASSWORD` | Docker | DB 관리자 비밀번호 (`docker-compose.yml`에서만 사용) |
| `JWT_SECRET` | 필수 | 로그인 토큰 서명 키 (32바이트 Base64) |
| `DATA_GO_KR_API_KEY` | 필수 | 공공데이터포털 LH API 인증키 (없으면 서버가 켜지지 않음) |
| `PROFILE_ENCRYPTION_KEY` | 추가 정보 저장 시 | 소득·자산·자동차 가액 암호화 키 (32바이트 Base64) |
| `ANTHROPIC_API_KEY` | AI 기능 사용 시 | Claude API 키 (조건 추출, 판정 설명, 챗봇) |
| `ANTHROPIC_EXPLANATION_MODEL` | 판정 설명 사용 시 | 판정 설명(16)에 쓸 모델 ID |
| `ANTHROPIC_CHATBOT_MODEL` | 챗봇 사용 시 | 챗봇(17)에 쓸 모델 ID |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | 알림 메일 사용 시 | 새 공고 알림을 보낼 Gmail 계정과 앱 비밀번호 |
| `NEW_NOTICE_MAIL_ENABLED` | 선택 (기본 `false`) | `true`면 새 공고 알림 메일을 보냄 |
| `NEW_NOTICE_MAIL_CRON` | 선택 (기본 매시 5분) | 알림 메일 보내는 주기 (cron) |
| `ZIPFIT_NOTICE_SCHEDULE_ENABLED` | 선택 (기본 꺼짐) | `true`면 LH · SH 공고 수집 · 신청현황 수집 · PDF 내려받기 · 마감 시각 읽기 · 조건 추출을 1시간마다 실행 (Claude 비용이 들어 한 서버에서만 켭니다) |
| `ZIPFIT_NOTICE_SCHEDULE_LIMIT` | 선택 (기본 `50`) | 예약 실행 한 번에 받고 추출할 공고 최대 건수 |
| `ZIPFIT_RECOMMENDATION_CRON` | 선택 (기본 매시 정각) | 추천 알림 메일 주기 (cron, `mail` 프로필을 켰을 때만) |
| `ZIPFIT_FRONTEND_URL` | 추천 메일 사용 시 | 추천 메일 속 공고 링크 앞부분 (예: `http://localhost:5173`) |

---

## 5. 프로젝트 구조

```
src/main/java/com/example/zipfit
├── controller   # API 주소 (인증, 회원, 공고, 판정, 챗봇, 관리자, 공통 코드, 지역)
├── service      # 업무 로직 (수집, 추출·검증, 판정 규칙 엔진, 챗봇, 알림 메일 등)
├── repository   # DB 조회·저장 (JPA, JdbcClient)
├── domain       # 엔티티
├── dto          # 요청·응답 모양
├── client       # 외부 API 호출 (LH 공공데이터, Claude)
├── jwt          # 토큰 발급·검사, 주소별 접근 규칙(SecurityPaths)
├── config       # 보안, 스케줄 등 설정
├── constant     # 상수·코드 (응답 코드, 추출 상태, 지역 목록 등)
├── error        # 공통 오류 응답
└── util         # 공통 응답, 개인정보 암호화 등

db/init/ZIPFIT - Schema.sql   # 표 21개 + 기본 데이터 + 기존 DB 갱신 구간
http/notice.http              # 공고 API 호출 예시
docs/images/erd.png           # ERD 그림
```

모든 응답은 같은 모양입니다: `{ "success", "status", "code", "message", "data" }`

---

## 6. 데이터베이스 (ERD)

![ZIPFIT ERD](docs/images/erd.png)

| 영역 | 표 |
| --- | --- |
| 회원 | `users`, `user_profile`, `refresh_token`, `notification_setting`, `notification_interest` |
| 공고 | `notice`, `notice_file`, `supply_unit`, `notice_rank_rule`(선정 순위 기준), `apply_status_post` · `notice_apply_status`(신청현황) |
| 조건 추출 | `eligibility_rule`(공고별 자격 조건, 핵심 표), `extraction_run`(추출 시도 기록), `rule_field`(조건 코드), `input_field`(입력 항목), `income_standard`(소득 기준표) |
| 운영 | `review_log`(관리자 검수 이력), `notification_log`(알림 발송 이력) |
| 사용자 답변 · 챗봇 | `user_answer`, `chat_session`, `chat_message` |

전체 정의는 `db/init/ZIPFIT - Schema.sql`에 있습니다.

---

## 7. API 목록

번호(No)는 팀 API 명세서의 번호입니다. 요청·응답 예시 등 자세한 내용은 팀 노션 'API 명세서'에 있습니다.
(2026-12-01 정리: '입력 정보 확인 링크 안내'는 따로 만들지 않고 17 챗봇 응답에 합쳐서, 그 뒤 번호를 한 칸씩 당겼습니다.)

| No | 방식 | 주소 | 설명 | 로그인 |
| --- | --- | --- | --- | --- |
| 7 | GET | `/notices` | 공고 목록 (유형·지역 검색) | 필요 |
| 8 | GET | `/notices/{noticeId}` | 공고 상세 (공급정보·첨부·최신 정정공고 번호) | 필요 |
| 9 | GET | `/notices/{noticeId}/rules` | 공고 자격 조건 (원문 근거·쪽수) | 필요 |
| 10 | GET | `/notices/region-counts` | 지역별 공고 수 | 필요 |
| 11 | POST | `/admin/notices/upload` | SH 공고문 PDF 등록 (등록 뒤 AI 조건 추출이 자동으로 돌고 검수 대기). 지금은 게시판 자동 수집이 기본이고 이 API는 예비 | 관리자 |
| 12 | GET | `/input-fields` | 기본 입력 항목 | 필요 |
| 13 | GET | `/notices/{noticeId}/extra-questions` | 공고별 추가 질문 | 필요 |
| 14 | GET | `/judgments` | 전체 공고 판정 (기본 정보 8개) | 필요 |
| 15 | POST | `/notices/{noticeId}/judgment` | 공고별 최종 판정 (추가 답변 포함) | 필요 |
| 16 | POST | `/notices/{noticeId}/judgment/explanation` | 판정 근거 설명 (AI) | 필요 |
| 17 | POST | `/chatbot/messages` | 챗봇 질의응답 (AI) · 물어본 항목의 확인 사이트 링크 포함 | 필요 |
| 18 | GET | `/chatbot/sessions` | 내 챗봇 대화 목록 (최근 활동 순) | 필요 |
| 19 | GET | `/chatbot/sessions/{sessionId}/messages` | 내 챗봇 대화 메시지 내역 | 필요 |
| 20 | DELETE | `/chatbot/sessions/{sessionId}` | 내 챗봇 대화 삭제 | 필요 |
| 22 | GET | `/admin/reviews` | 검수 대상 목록 | 관리자 |
| 23 | GET | `/admin/reviews/{noticeId}` | 검수 상세 (추출값·원문 근거·추출 기록) | 관리자 |
| 24 | PUT | `/admin/rules/{ruleId}` | 검수 조건 수정 (수정 전후 값을 이력에 저장) | 관리자 |
| 25 | POST | `/admin/reviews/{noticeId}/approve` | 검수 승인 (승인한 공고만 판정에 쓰임) | 관리자 |
| 26 | GET | `/admin/review-logs` | [모든 공고의 수정·승인 이력](docs/api-26-admin-review-logs.md) (공고 제목 포함, 최신순) | 관리자 |
| 27 | POST | `/auth/signup` | 회원가입 | - |
| 28 | GET | `/auth/check-email` | 이메일 중복 확인 | - |
| 29 | POST | `/auth/login` | 로그인 | - |
| 30 | POST | `/auth/refresh` | 토큰 재발급 | - |
| 31 | POST | `/auth/logout` | 로그아웃 | - |
| 32 · 33 | GET · PUT | `/users/me/profile` | 내 기본 정보 조회 · 수정 | 필요 |
| 34 | DELETE | `/users/me` | 회원 탈퇴 | 필요 |
| 35 · 36 | GET · PUT | `/users/me/notification-setting` | 알림 설정 조회 · 수정 | 필요 |
| 37 · 38 | GET · POST | `/users/me/notification-interests` | 관심 조건 조회 · 등록 | 필요 |
| 39 | DELETE | `/users/me/notification-interests/{interestId}` | 관심 조건 삭제 | 필요 |
| 41 | GET | `/common/code/{commTypCd}` | 공통 코드 | - |
| 42 · 43 | GET · PUT | `/users/me` | 내 계정 정보 조회 · 수정 | 필요 |
| 44 | PUT | `/users/me/password` | 비밀번호 변경 | 필요 |
| 45 | GET | `/regions` | 지역 목록 | - |
| 46 | GET | `/admin/notices/sh` | SH 공고 등록 목록 | 관리자 |
| 47 | POST | `/admin/reviews/{noticeId}/rules` | 검수 조건 추가 | 관리자 |
| 48 | GET | `/admin/notices/{noticeId}/pdf` | 검수 화면 공고문 PDF 보기 | 관리자 |
| 49 | POST | `/notices/{noticeId}/ranks` | 내 선정 순위 (거주지 · 청약 납입 횟수, 저장 안 함) | 필요 |
| 50 | GET | `/notices/{noticeId}/apply-status` | 공고 신청현황 (신청자 수 · 경쟁률) | 필요 |
| 51 | POST | `/admin/notices/ranks/extract` | 선정 순위 기준 추출 실행 (AI, 아직 안 뽑은 LH 공고) | 관리자 |
| 52 | POST | `/admin/notices/apply-status/collect` | 신청현황 수집 실행 | 관리자 |
| 53 | POST | `/admin/notices/deadlines/read` | 공고문에서 인터넷 접수 마감 시각 읽기 실행 | 관리자 |
| 명세 외 | GET | `/admin/reviews/{noticeId}/history` | [공고 1개의 수정·승인 이력](docs/api-27-admin-review-history.md) | 관리자 |

내부에서 도는 작업(예약 실행, 1시간마다): 마감 지난 공고 닫기, SH 모집공고 수집 · 추출, LH 공고 목록·상세·공급정보 수집(1~3), 신청현황 수집(52), 공고문 내려받기(4), 마감 시각 읽기(53), 조건 추출 Haiku · 재추출 Sonnet(5·6). 메일: 추천 알림(21), 새 공고 알림(40)

명세 API 53개를 모두 만들었습니다 (2026-12-04, 49~53 추가).

---

## 8. 판정 규칙

- 추출 상태가 `APPROVED`인 공고의 검증된 조건만 비교합니다.
- 공통 조건은 모두 충족해야 하고, 대상 계층이 여러 개면 어느 한 계층의 조건을 모두 충족하면 됩니다. 순위가 있으면 어느 한 순위를 충족하면 됩니다.
- 가구원 수·자녀 수·맞벌이로 나뉜 소득 줄은 내 정보에 맞는 한 줄을 골라 비교합니다.
- 숫자는 상한·하한을 포함해 비교합니다. **금액은 모두 원 단위**입니다.

| 조건 코드 (`eligibility_rule.field_code`) | 비교할 값 |
| --- | --- |
| `AGE_MIN`, `AGE_MAX` | 생년월일 → 모집공고일 기준 만 나이 |
| `HOUSEHOLD_SIZE_MIN`, `HOUSEHOLD_SIZE_MAX` | 가구원 수 (명) |
| `MONTHLY_INCOME_MAX` | 본인 월소득 (원) |
| `TOTAL_ASSETS_SELF_MAX`, `TOTAL_ASSETS_HOUSEHOLD_MAX` | 본인 · 세대 총자산 (원) |
| `CAR_VALUE_SELF_MAX`, `CAR_VALUE_HOUSEHOLD_MAX` | 본인 · 세대 자동차 가액 (원) |
| `HOMELESS_SELF_EQ`, `HOMELESS_HOUSEHOLD_EQ` | 본인 · 가구원 무주택 여부 |
| `OCCUPATION_GROUP_EQ` | 학업·직업 상태 |
| `MARITAL_STATUS_EQ`, `MARRIAGE_DURATION_MONTHS_MAX` | 회원가입 때 받은 혼인 여부 · 혼인일 |
| `MINOR_CHILD_COUNT_MIN/MAX`, `YOUNGEST_CHILD_BIRTH_DATE_MIN`, `SUBSCRIPTION_PAYMENT_COUNT_MIN`, `RESIDENCE_REGION_EQ` | 공고별 추가 질문의 답 (미성년 자녀 수, 막내 자녀 출생일, 청약통장 납입 횟수, 거주 지역) |
| `EXCLUSION` (신청 제한 사유), `INFO` (참고 사항) | 입력 없이 통과로 보고 조건 목록에 그대로 보여 줌 |
| `OTHER` (기타) | 비교할 입력이 없어 확인 필요 |

결과는 `ELIGIBLE`(신청 가능) · `INELIGIBLE`(신청 불가) · `NEEDS_REVIEW`(확인 필요) 중 하나입니다. 확인 필요일 때는 이유(`reviewReason`: `NOTICE_NOT_APPROVED` 공고 조건 검수 중 / `ADDITIONAL_ANSWERS_REQUIRED` 추가 질문에 답하면 확정 가능 / `PROFILE_OR_RULES_UNAVAILABLE` 내 정보나 조건을 더 확인해야 함)를 함께 줍니다. 조건 코드와 입력 항목의 연결은 스키마 파일의 `rule_field` 등록 구문에 있습니다.

판정 설명(16)은 같은 규칙 엔진의 결과를 Claude에 넘겨 문장으로 바꿉니다. `ANTHROPIC_API_KEY`나 `ANTHROPIC_EXPLANATION_MODEL`이 없거나 요청이 실패하면 `503 JUDGMENT_EXPLANATION_UNAVAILABLE`을 돌려줍니다.

---

## 9. 팀과 역할

| 역할 | 이름 | 담당 |
| --- | --- | --- |
| A | 박병욱 | LH 공공 API 연동, 공고문 파일 처리, AI 조건 추출·검증, 자동 수집 배치, 선정 순위 · 신청현황 · 마감 시각 |
| B | 장승훈 | 판정 규칙 엔진, AI 근거 설명·챗봇, 관리자 검수, SH 공고 자동 수집 · 등록, 추천 알림 메일 |
| C | 신우호 (팀장) | 회원·인증(JWT), 개인정보 암호화, 새 공고 알림 메일, 공통 코드, 프론트엔드(추천 TOP 3 · 판정 탭 포함), AWS 배포 · CI/CD |
| D | 김하은 | 알림 설정·관심 조건, 지역 목록, 챗봇 대화 기록, 관리자 수정 이력 |

---

## 10. 개발 규칙

- 브랜치: `main` ← `develop` ← `feature/*`. `develop`에서 `feature/기능이름`을 만들어 작업하고 PR로 합칩니다.
- `.env`, `build/`, `.idea` 같은 파일은 커밋하지 않습니다.
- 기존 DB 구조를 바꾸면 스키마 파일의 '기존 DB 갱신' 구간에 다시 실행해도 안전한 문장(`IF NOT EXISTS`, `ON DUPLICATE KEY UPDATE`)으로 넣습니다.
