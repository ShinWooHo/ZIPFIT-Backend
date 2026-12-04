package com.example.zipfit.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/**
 * 프로젝트 전체 오류 목록
 * 각 오류는 HTTP 상태 코드 + 화면에 보일 메시지
 * 이름(name())이 응답 JSON의 "code"로 나감. 예) "DUPLICATE_EMAIL"
 * 새 오류가 필요하면 담당 묶음(공통, 회원, 공고 등) 추가
 * 사용: throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    NOTICE_PDF_REQUIRED(HttpStatus.BAD_REQUEST, "등록할 공고문 PDF를 선택해 주세요."), // 파일을 보내지 않았거나 파일 내용이 비었을 때 사용
    INVALID_NOTICE_PDF(HttpStatus.BAD_REQUEST, "PDF 형식의 공고문을 올려 주세요."), // 업로드 파일에 PDF 헤더가 없을 때 사용
    INVALID_NOTICE_TITLE(HttpStatus.BAD_REQUEST, "공고 제목을 1~300자로 입력해 주세요."), // 제목이 비었거나 저장 가능한 길이를 넘을 때 사용
    INVALID_NOTICE_URL(HttpStatus.BAD_REQUEST, "SH 공식 공고 게시글의 HTTPS 주소를 입력해 주세요."), // 공고 주소가 비었거나 올바르지 않을 때 사용
    INVALID_NOTICE_FILENAME(HttpStatus.BAD_REQUEST, "공고문 파일명을 300자 이내로 줄여 주세요."), // 원래 파일명이 저장 가능한 길이를 넘을 때 사용
    DUPLICATE_SH_NOTICE_PDF(HttpStatus.CONFLICT, "이미 등록한 SH 공고문 PDF입니다."), // 같은 PDF 내용으로 다시 등록할 때 사용
    UPLOAD_TOO_LARGE(HttpStatus.valueOf(413), "업로드 용량 제한을 초과했습니다."), // 파일이나 요청 전체가 서버 설정의 업로드 한도를 넘었을 때 사용
    NOTICE_NOT_FOUND(HttpStatus.NOT_FOUND, "공고를 찾을 수 없습니다."),
    INVALID_RANK_RESIDENCE(HttpStatus.BAD_REQUEST, "거주지를 시·도, 시·군·구 순서의 정식 이름으로 띄어 써 주세요. 예: 경기도 이천시 갈산동"), // 내 순위 계산에 쓸 수 없는 거주지 형식
    APPLY_STATUS_COLLECT_RUNNING(HttpStatus.CONFLICT, "신청현황 수집이 이미 실행 중입니다."), // 같은 글을 두 번 받지 않게 막음
    NOTICE_RANK_EXTRACT_RUNNING(HttpStatus.CONFLICT, "순위 추출이 이미 실행 중입니다."), // 같은 공고를 두 번 추출하지 않게 막음
    REVIEW_RULE_NOT_FOUND(HttpStatus.NOT_FOUND, "수정할 수 있는 검수 대상 조건을 찾을 수 없습니다."),
    NOTICE_REVIEW_RULES_REQUIRED(HttpStatus.CONFLICT, "자격 조건이 없는 공고는 승인할 수 없습니다."),
    INVALID_RULE_FIELD_CODE(HttpStatus.BAD_REQUEST, "등록된 조건 코드를 입력해 주세요."),
    EXTRA_QUESTIONS_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "공고별 추가 질문을 불러올 수 없습니다."),
    JUDGMENT_EXPLANATION_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "판정 설명을 생성할 수 없습니다. 잠시 후 다시 시도해 주세요."),
    CHATBOT_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "챗봇 답변을 생성할 수 없습니다. 잠시 후 다시 시도해 주세요."),
    CHAT_SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "챗봇 대화를 찾을 수 없습니다."),
    CHAT_CONSENT_REQUIRED(HttpStatus.FORBIDDEN, "챗봇 이용에 동의해 주세요."),

    // 공통 (모든 기능에서 사용)
    INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값을 확인해 주세요."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "잠시 후 다시 시도해 주세요."),
    DATA_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "데이터를 불러올 수 없습니다. 잠시 후 다시 시도해 주세요."), // DB에 연결할 수 없을 때 사용해요.
    INVALID_REQUEST_BODY(HttpStatus.BAD_REQUEST, "요청 형식이 올바르지 않습니다."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 주소를 찾을 수 없습니다."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청 방식입니다."),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "지원하지 않는 요청 형식입니다."),
    COMMON_CODE_NOT_FOUND(HttpStatus.NOT_FOUND, "없는 공통 코드 종류입니다."),

    // 회원 (인증·회원가입 내 정보)
    MARRIAGE_DATE_REQUIRED(HttpStatus.BAD_REQUEST, "기혼이면 혼인일을 입력해 주세요."),
    DUPLICATE_EMAIL(HttpStatus.CONFLICT, "이미 가입된 이메일 입니다."),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "회원 정보를 찾을 수 없습니다."),
    CURRENT_PASSWORD_MISMATCH(HttpStatus.BAD_REQUEST, "현재 비밀번호가 올바르지 않습니다."),
    SAME_PASSWORD(HttpStatus.BAD_REQUEST, "새 비밀번호가 현재 비밀번호와 같습니다."),

    // 인증
    LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    EXPIRED_ACCESS_TOKEN(HttpStatus.UNAUTHORIZED, "로그인이 만료되었습니다."),
    INVALID_ACCESS_TOKEN(HttpStatus.UNAUTHORIZED, "유효하지 않은 인증 정보입니다."),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "다시 로그인해 주세요."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),

    // 기본 입력 항목 조회에 실패했을 때 사용하는 오류 코드
    INPUT_FIELDS_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "기본 입력 항목을 불러올 수 없습니다."),

    // 알림 설정
    NOTIFICATION_SETTING_NOT_FOUND(HttpStatus.NOT_FOUND, "알림 설정을 찾을 수 없습니다."),
    INTEREST_NOT_FOUND(HttpStatus.NOT_FOUND, "관심 조건을 찾을 수 없습니다."),
    INVALID_NOTIFICATION_INTEREST(HttpStatus.BAD_REQUEST, "관심 지역 또는 공급 유형 하나를 올바르게 입력해 주세요."),
    DUPLICATE_NOTIFICATION_INTEREST(HttpStatus.CONFLICT, "이미 등록된 관심 조건입니다."),

    NOTICE_PDF_NOT_FOUND(HttpStatus.NOT_FOUND, "공고문 PDF를 찾을 수 없습니다."), // 관리자 검수 화면에서 볼 공고문 파일이 서버에 없을 때

    RECOMMENDATION_NOT_ALLOWED(HttpStatus.CONFLICT, "추천 알림을 먼저 켜 주세요."), // 알림을 꺼 둔 회원은 테스트 메일을 보내지 않아요.
    TEST_MAIL_NOT_CONFIGURED(HttpStatus.SERVICE_UNAVAILABLE, "발신 이메일과 애플리케이션 비밀번호를 설정해 주세요."), // 메일 설정이 비어 있을 때 알려줘요.
    TEST_MAIL_SEND_FAILED(HttpStatus.BAD_GATEWAY, "테스트 메일 발송에 실패했습니다. 서버 로그를 확인해 주세요."); // SMTP가 발송을 처리하지 못했을 때 알려줘요.


    private final HttpStatus status; // 응답 HTTP 상태코드
    private final String message;    // 화면에 보이는 메시지
}
