# API 27. 관리자 수정 이력 조회

## 개요

| 항목 | 내용 |
|---|---|
| API 이름 | 관리자 수정 이력 조회 |
| 메서드 | `GET` |
| URL | `/admin/reviews/{noticeId}/history` |
| 권한 | 관리자(`ADMIN`) 로그인 필요 |
| 설명 | 공고의 조건 수정 및 검수 승인 이력을 최신순으로 조회합니다. |

## Request

### Header

| 이름 | 값 | 필수 |
|---|---|---|
| `Authorization` | `Bearer {accessToken}` | O |

GET 요청이므로 Request Body는 없습니다. `Content-Type` 헤더도 필요하지 않습니다.

### Path Variable

| 이름 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `noticeId` | `Long` | O | 이력을 조회할 공고 ID. 양의 정수여야 합니다. |

Postman 예시:

```text
GET http://localhost:8080/admin/reviews/108/history
Authorization: Bearer {관리자 accessToken}
```

## Response

### 성공 (200 OK)

응답은 공통 응답 형식을 사용합니다. 이력이 없으면 `data`는 빈 배열(`[]`)입니다.

```json
{
  "success": true,
  "status": 200,
  "code": "NOTICE_REVIEW_HISTORY_FETCHED",
  "message": "관리자 수정 이력을 조회했습니다.",
  "data": [
    {
      "reviewId": 3,
      "noticeId": 108,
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

### `data` 항목

| 필드 | 타입 | 설명 |
|---|---|---|
| `reviewId` | `Long` | 수정 이력 ID |
| `noticeId` | `Long` | 공고 ID |
| `ruleId` | `Long` 또는 `null` | 수정한 조건 ID. 공고 승인 이력에서는 `null`입니다. |
| `adminId` | `Long` 또는 `null` | 작업한 관리자 ID. 관리자가 삭제된 경우 `null`입니다. |
| `adminName` | `String` 또는 `null` | 작업한 관리자 이름. 관리자가 삭제된 경우 `null`입니다. |
| `beforeValue` | `String` | 작업 전 값. 조건 수정 시에는 JSON 형식의 문자열이고, 승인 시에는 공고 상태 값입니다. |
| `afterValue` | `String` | 작업 후 값. 조건 수정 시에는 JSON 형식의 문자열이고, 승인 시에는 공고 상태 값입니다. |
| `resultStatus` | `String` | 작업 구분: 조건 수정은 `EDIT`, 공고 승인은 `APPROVE` |
| `reviewedAt` | `String` | 작업 시각(ISO 형식, 예: `2026-12-01T10:00:00`) |

승인 이력의 `beforeValue`와 `afterValue`는 각각 `REVIEW_REQUIRED`, `APPROVED`입니다. 목록은 `reviewedAt` 내림차순이며, 시간이 같으면 `reviewId` 내림차순입니다.

## 실패

| HTTP 상태 | 코드 | 발생 조건 |
|---|---|---|
| `400 Bad Request` | `INVALID_INPUT` | `noticeId`가 양의 정수가 아닌 경우 |
| `401 Unauthorized` | `UNAUTHORIZED`, `INVALID_ACCESS_TOKEN`, `EXPIRED_ACCESS_TOKEN` | 토큰이 없거나 유효하지 않거나 만료된 경우 |
| `403 Forbidden` | `FORBIDDEN` | 로그인했지만 관리자 권한이 없는 경우 |
| `404 Not Found` | `NOTICE_NOT_FOUND` | 해당 공고가 존재하지 않는 경우 |
| `503 Service Unavailable` | `DATA_UNAVAILABLE` | 데이터베이스를 사용할 수 없는 경우 |
| `500 Internal Server Error` | `INTERNAL_ERROR` | 그 밖의 서버 내부 오류 |

오류 응답 예시:

```json
{
  "success": false,
  "status": 404,
  "code": "NOTICE_NOT_FOUND",
  "message": "공고를 찾을 수 없습니다."
}
```