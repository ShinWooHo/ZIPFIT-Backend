package com.example.zipfit.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/**
 * 프로젝트 전체 성공 코드 목록
 * 각 코드는 HTTP 상태 코드 + 화면에 보여줄 문구를 가짐.
 * 이름(name())이 응답 JSON의 "code"로 나감. 예) "SIGNUP_SUCCESS"
 * 새로 만드는 API는 담당 묶음 (회원, 공고) 추가
 * 사용: ApiResponse.success(SuccessCode.SIGNUP_SUCCESS, data)
 */
@Getter
@RequiredArgsConstructor
public enum SuccessCode {

    // 공통
    COMMON_CODES_FETCHED(HttpStatus.OK, "공통 코드를 조회했습니다."),

    // 공고
    NOTICE_UPLOADED(HttpStatus.CREATED, "SH 공고문을 등록했습니다."), // 공고가 새로 등록되면 HTTP 201을 반환
    SH_NOTICES_FETCHED(HttpStatus.OK, "등록한 SH 공고를 조회했습니다."), // 등록 내역 조회에 성공하면 HTTP 200을 반환
    NOTICE_REVIEWS_FETCHED(HttpStatus.OK, "검수 대상 공고를 조회했습니다."),
    NOTICE_REVIEW_FETCHED(HttpStatus.OK, "검수 대상 공고 상세를 조회했습니다."),
    NOTICE_REVIEW_HISTORY_FETCHED(HttpStatus.OK, "관리자 수정 이력을 조회했습니다."),
    ADMIN_REVIEW_LOGS_FETCHED(HttpStatus.OK, "전체 공고의 관리자 수정 이력을 조회했습니다."),
    NOTICE_RULE_CREATED(HttpStatus.CREATED, "공고 자격 조건을 등록했습니다."),
    NOTICE_RULE_UPDATED(HttpStatus.OK, "공고 자격 조건을 수정했습니다."),
    NOTICE_REVIEW_APPROVED(HttpStatus.OK, "공고 검수를 승인했습니다."),
    NOTICE_LIST_FETCHED(HttpStatus.OK, "공고 목록을 조회했습니다."),
    NOTICE_DETAIL_FETCHED(HttpStatus.OK, "공고 상세를 조회했습니다."),
    NOTICE_RULES_FETCHED(HttpStatus.OK, "공고 자격 조건을 조회했습니다."),
    NOTICE_REGION_COUNTS_FETCHED(HttpStatus.OK, "지역별 공고 수를 조회했습니다."),
    NOTICE_RANKS_FETCHED(HttpStatus.OK, "공고 선정 순위를 조회했습니다."),
    NOTICE_RANKS_EXTRACTED(HttpStatus.OK, "공고 선정 순위를 추출했습니다."),
    NOTICE_DEADLINES_READ(HttpStatus.OK, "공고문에서 접수 마감 시각을 읽었습니다."),
    NOTICE_APPLY_STATUS_FETCHED(HttpStatus.OK, "공고 신청현황을 조회했습니다."),
    NOTICE_APPLY_STATUS_COLLECTED(HttpStatus.OK, "LH 신청현황을 수집했습니다."),
    REGIONS_FETCHED(HttpStatus.OK, "지역 목록을 조회했습니다."),

    // 회원
    SIGNUP_SUCCESS(HttpStatus.CREATED, "회원가입이 완료되었습니다."),
    EMAIL_AVAILABLE(HttpStatus.OK, "사용할 수 있는 이메일 입니다."),
    LOGIN_SUCCESS(HttpStatus.OK, "로그인 됐습니다."),
    RECOMMENDATION_TEST_MAIL_ACCEPTED(HttpStatus.OK, "테스트 메일을 SMTP 서버가 접수했습니다."), // 메일 서버가 발송을 받아들였을 때 써요.
    LOGOUT_SUCCESS(HttpStatus.OK, "로그아웃 됐습니다."),
    MY_ACCOUNT_FETCHED(HttpStatus.OK, "계정 정보를 조회했습니다."),
    PASSWORD_CHANGED(HttpStatus.OK, "비밀번호를 변경했습니다. 다시 로그인해 주세요."),

    // 토큰
    TOKEN_REFRESHED(HttpStatus.OK, "토큰이 재발급되었습니다."),


    // 입력 항목
    BASIC_INPUT_FIELDS_FETCHED(HttpStatus.OK, "기본 입력 항목을 조회했습니다."),
    EXTRA_QUESTIONS_FETCHED(HttpStatus.OK, "공고별 추가 질문을 조회했습니다."),
    // 전체 공고 판정 목록이 비어 있어도 조회가 성공하면 HTTP 200을 반환한다.
    JUDGMENTS_FETCHED(HttpStatus.OK, "전체 공고 판정 결과를 조회했습니다."),
    // 실제 신청 자격은 공통 응답의 data.status에 담는다.
    FINAL_JUDGMENT_EVALUATED(HttpStatus.OK, "공고별 최종 판정 결과를 조회했습니다."),
    JUDGMENT_EXPLAINED(HttpStatus.OK, "공고별 판정 근거를 설명했습니다."),
    CHATBOT_ANSWERED(HttpStatus.OK, "챗봇 답변을 생성했습니다."),
    CHATBOT_SESSIONS_FETCHED(HttpStatus.OK, "챗봇 대화 목록을 조회했습니다."),
    CHATBOT_SESSION_FETCHED(HttpStatus.OK, "챗봇 대화 내역을 조회했습니다."),
    CHATBOT_SESSION_DELETED(HttpStatus.OK, "챗봇 대화를 삭제했습니다."),

    // 알림 설정
    NOTIFICATION_SETTING_FETCHED(HttpStatus.OK, "알림 설정을 조회했습니다."),
    NOTIFICATION_SETTING_UPDATED(HttpStatus.OK, "알림 설정이 수정되었습니다."),
    INTERESTS_FETCHED(HttpStatus.OK, "관심 조건을 조회했습니다."),
    INTEREST_REGISTERED(HttpStatus.CREATED, "관심 조건을 등록했습니다."),
    INTEREST_DELETED(HttpStatus.OK, "관심 조건을 삭제했습니다."),

    // 내 추가 정보
    PROFILE_FETCHED(HttpStatus.OK, "추가 정보 조회 성공"),
    PROFILE_SAVED(HttpStatus.OK, "추가 정보를 저장했습니다."),
    MY_ACCOUNT_UPDATED(HttpStatus.OK, "계정 정보를 수정했습니다."),

    // 회원 탈퇴
    WITHDRAW_SUCCESS(HttpStatus.OK, "회원 탈퇴가 완료되었습니다.");


    private final HttpStatus status;
    private final String message;
}
