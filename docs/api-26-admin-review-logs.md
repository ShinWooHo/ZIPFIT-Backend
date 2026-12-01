# API 26. 관리자 전체 수정 이력 조회

## 개요

| 항목 | 내용 |
|---|---|
| API 이름 | 관리자 전체 수정 이력 조회 |
| 메서드 | `GET` |
| URL | `/admin/review-logs` |
| 권한 | 관리자(`ADMIN`) 로그인 필요 |
| 설명 | 모든 공고의 조건 수정 및 검수 이력을 공고 제목과 함께 최신순으로 조회합니다. |

## Request

### Header

| 이름 | 값 | 필수 |
|---|---|---|
| `Authorization` | `Bearer {accessToken}` | O |

GET 요청이므로 Request Body는 없습니다.

요청 예시:

```text
GET http://localhost:8080/admin/review-logs
Authorization: Bearer {관리자 accessToken}
```

## Response

### 성공 (200 OK)

응답은 공통 응답 형식을 사용합니다. 이력이 없으면 `data`는 빈 배열(`[]`)입니다.

```json
{
  "success": true,
  "status": 200,
  "code": "ADMIN_REVIEW_LOGS_FETCHED",
  "message": "전체 공고의 관리자 수정 이력을 조회했습니다.",
  "data": [
    {
      "reviewId": 3,
      "noticeId": 108,
      "noticeTitle": "청년안심주택 입주자 모집",
      "ruleId": 42,
      "adminId": 7,
      "adminName": "관리자",
      "beforeValue": "{\"valueNum\":3000000}",
      "afterValue": "{\"valueNum\":3200000}",
      "resultStatus": "EDIT",
      "reviewedAt": "2026-12-01T10:00:00"
    }
  ]
}
```

| 필드 | 설명 |
|---|---|
| `reviewId` | 수정 이력 ID (`Long`) |
| `noticeId` | 공고 ID (`Long`) |
| `noticeTitle` | 공고 제목 (`String` 또는 `null`) |
| `ruleId` | 수정한 조건 ID (`Long` 또는 `null`) |
| `adminId` | 작업한 관리자 ID (`Long` 또는 `null`) |
| `adminName` | 작업한 관리자 이름 (`String` 또는 `null`) |
| `beforeValue` | 작업 전 값 |
| `afterValue` | 작업 후 값 |
| `resultStatus` | 작업 구분. 조건 수정은 `EDIT`, 공고 승인은 `APPROVE` |
| `reviewedAt` | 작업 시각(ISO 형식) |

목록은 `reviewedAt` 내림차순이며, 시간이 같으면 `reviewId` 내림차순입니다. 공고 제목이 없는 이력도 목록에서 제외하지 않고 `noticeTitle: null`로 반환합니다.

## 실패

| HTTP 상태 | 코드 | 발생 조건 |
|---|---|---|
| `401 Unauthorized` | `UNAUTHORIZED`, `INVALID_ACCESS_TOKEN`, `EXPIRED_ACCESS_TOKEN` | 토큰이 없거나 유효하지 않거나 만료된 경우 |
| `403 Forbidden` | `FORBIDDEN` | 로그인했지만 관리자 권한이 없는 경우 |
| `503 Service Unavailable` | `DATA_UNAVAILABLE` | 데이터베이스를 사용할 수 없는 경우 |
| `500 Internal Server Error` | `INTERNAL_ERROR` | 그 밖의 서버 내부 오류 |