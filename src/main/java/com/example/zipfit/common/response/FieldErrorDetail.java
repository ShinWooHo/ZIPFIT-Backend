package com.example.zipfit.common.response;

/**
 * 입력값 검사 실패 시 칸 하나의 오류 정보
 * ApiResponse의 errors 목록에 담겨서 프론트로 감
 * 프론트는 Field로 어느 입력값인지 찾고, 그 칸 밑에 reason을 보여주면 됨.
 * 예: { "field" : "email", "reason" : "이메일 형식이 올바르지 않습니다." }
 * @param field
 * @param reason
 */
public record FieldErrorDetail(
        String field,       // 틀린 필드 이름 (DTO의 필드 이름, 예: email)
        String reason) {    // 틀린 이유 (DTO 검사 표시에 쓴 message)
}
