package com.example.zipfit.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/**
 * 프로젝트 전체 오류 목록
 * 각 오류는 HTTP 상태 코드 + 화면에 보일 메시지
 * 이름(name())이 응답 JSON의 "code"로 나감. 예) "DUPLICATE_EMAIL"
 * 새 오류가 필요하면 담당 묶음(공통, 회원, 공고 등) 추가
 * 사용: throw new BunsinessException(ErrorCode.DUPLICATE_EMAIL);
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // 공통 (모든 기능에서 사용)
    INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값을 확인해 주세요."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "잠시 후 다시 시도해 주세요."),
    DATA_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "데이터를 불러올 수 없습니다. 잠시 후 다시 시도해 주세요."), // DB에 연결할 수 없을 때 사용해요.
    INVALID_REQUEST_BODY(HttpStatus.BAD_REQUEST, "요청 형식이 올바르지 않습니다."),

    // 회원 (인증·회원가입 내 정보)
    MARRIAGE_DATE_REQUIRED(HttpStatus.BAD_REQUEST, "기혼이면 혼인일을 입력해 주세요."),
    DUPLICATE_EMAIL(HttpStatus.CONFLICT, "이미 가입된 이메일 입니다."),

    // 인증
    LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    EXPIRED_ACCESS_TOKEN(HttpStatus.UNAUTHORIZED, "로그인이 만료되었습니다."),
    INVALID_ACCESS_TOKEN(HttpStatus.UNAUTHORIZED, "유효하지 않은 인증 정보입니다."),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "다시 로그인해 주세요."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),

    // 공고
    NOTICE_NOT_FOUND(HttpStatus.NOT_FOUND, "공고를 찾을 수 없습니다."),
    INPUT_FIELDS_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "기본 입력 항목을 불러올 수 없습니다.");

    private final HttpStatus status; // 응답 HTTP 상태코드
    private final String message;    // 화면에 보이는 메시지
}
