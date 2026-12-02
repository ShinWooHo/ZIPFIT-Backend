package com.example.zipfit.error;

import com.example.zipfit.error.exception.BusinessException;
import com.example.zipfit.dto.ApiResponse;
import jakarta.servlet.http.HttpServletRequest; // 업로드 요청 전체의 바이트 수를 확인
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataAccessResourceFailureException; // DB에 연결할 수 없을 때 발생하는 예외예요.
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException; // 서버가 폼을 읽는 중 업로드 한도를 넘으면 발생
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.servlet.resource.NoResourceFoundException;


import java.util.ArrayList;
import java.util.List;

/**
 * 전체 예외 처리 창구
 * 모든 Controller에서 빠져나온 예외를 여기서 받아 ApiResponse(JSON)로 바꿈.
 * 덕분에 service는 예외만 던지면 되고, Controller마다 try-catch를 쓸 필요가 없음.
 * 예외 종류마다 메소드가 하나씩 있음
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MaxUploadSizeExceededException.class) // 컨트롤러에 도달하기 전에 발생한 용량 초과 오류를 받음
    public ResponseEntity<ApiResponse<Void>> handleUploadTooLarge( // 용량 초과 원인을 서버 로그에 남기고 공통 오류를 반환
            MaxUploadSizeExceededException e, // 멀티파트 처리 중 발생한 예외와 원인을 받음
            HttpServletRequest request // 요청 헤더에 표시된 전체 크기를 읽음
    ) {
        Throwable cause = e.getMostSpecificCause(); // 프레임워크가 감싼 예외에서 실제 거절 원인을 찾음
        log.warn("Upload rejected. requestBytes={}, limitBytes={}, causeType={}, cause={}", // 요청과 제한을 비교할 수 있게 로그 형식을 지정
                request.getContentLengthLong(), e.getMaxUploadSize(), // 확인할 수 없는 크기는 -1로 표시
                cause.getClass().getSimpleName(), cause.getMessage()); // 파일 한도와 요청 전체 한도를 구분할 수 있는 원인을 기록
        ErrorCode errorCode = ErrorCode.UPLOAD_TOO_LARGE; // 용량 초과에 해당하는 HTTP 413과 안내 문구를 선택
        return ResponseEntity.status(errorCode.getStatus()).body(ApiResponse.fail(errorCode)); // 상태 코드와 오류 본문을 함께 반환
    }

    /**
     * 우리가 던진 예외 처리 (이메일 중복 등)
     * ErrorCode에 적힌 상태 코드와 문구로 응답.
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusiness(BusinessException e) {
        ErrorCode errorCode = e.getErrorCode();

        return ResponseEntity.status(errorCode.getStatus()).body(ApiResponse.fail(errorCode));
    }

    /**
     * DTO 검사 실패 처리 (@NotBlank, @Email @Size 등)
     * 어느 칸이 왜 틀렸는지 errors에 담아서 400으로 응답.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException e) {
        ErrorCode errorCode = ErrorCode.INVALID_INPUT;

        List<FieldErrorDetail> errors = new ArrayList<>();

        for (FieldError fieldError : e.getBindingResult().getFieldErrors()) {
            errors.add(new FieldErrorDetail(fieldError.getField(), fieldError.getDefaultMessage()));
        }

        return ResponseEntity.status(errorCode.getStatus()).body(ApiResponse.fail(errorCode, errors));
    }

    /**
     * JSON을 읽을 수 없을 때 (형식이 깨졌거나, enum에 없는 값, 날짜 형식 오류 등)
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotReadable(HttpMessageNotReadableException e) {
        ErrorCode errorCode = ErrorCode.INVALID_REQUEST_BODY;

        return ResponseEntity.status(errorCode.getStatus()).body(ApiResponse.fail(errorCode));
    }

    /**
     * DB 연결에 실패하면 잠시 데이터를 불러올 수 없다는 뜻의 HTTP 503을 보내요.
     * 화면에는 공통 오류 코드 DATA_UNAVAILABLE을 보내고, 자세한 예외는 서버 로그에 남겨요.
     */
    @ExceptionHandler(DataAccessResourceFailureException.class) // 이 종류의 DB 오류는 아래 메서드가 처리해요.
    public ResponseEntity<ApiResponse<Void>> handleDataUnavailable(DataAccessResourceFailureException e) { // DB를 사용할 수 없을 때 실행돼요.
        log.warn("데이터 저장소를 사용할 수 없습니다.", e); // 자세한 원인은 서버 로그에 남겨요.
        ErrorCode errorCode = ErrorCode.DATA_UNAVAILABLE; // 다시 시도할 수 있도록 503 응답을 골라요.
        return ResponseEntity.status(errorCode.getStatus()).body(ApiResponse.fail(errorCode)); // 상태 코드와 오류 이름을 JSON으로 돌려줘요.
    } // DB 연결 실패 처리를 마쳐요.

    /**
     * 예상 못한 모든 예외 처리 (마지막 안전망)
     * 원인은 로그에만 남기고 응답에는 넣지 않음.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleException(Exception e) {
        log.error("Unexcepted error", e);

        ErrorCode errorCode = ErrorCode.INTERNAL_ERROR;

        return ResponseEntity.status(errorCode.getStatus()).body(ApiResponse.fail(errorCode));
    }

    /**
     * 주소 값(@RequestParam 등) 검사 실패 처리
     * 예: /auth/check-email?email=dd -> 400 + errors
     */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiResponse<Void>> handlerMethodValidation(HandlerMethodValidationException e) {
        ErrorCode errorCode = ErrorCode.INVALID_INPUT;

        List<FieldErrorDetail> errors = new ArrayList<>();
        for(ParameterValidationResult result : e.getParameterValidationResults()) {
            String field = result.getMethodParameter().getParameterName();
            for(MessageSourceResolvable error : result.getResolvableErrors()) {
                errors.add(new FieldErrorDetail(field, error.getDefaultMessage()));
            }
        }

        return ResponseEntity.status(errorCode.getStatus()).body(ApiResponse.fail(errorCode, errors));
    }

    /**
     * 주소 값의 형식이 틀렸을 때 처리
     * 예: /notices/abc, /notices?page=abc -> 400 + errors
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        ErrorCode errorCode = ErrorCode.INVALID_INPUT;

        List<FieldErrorDetail> errors = List.of(new FieldErrorDetail(e.getName(), "형식이 올바르지 않습니다."));

        return ResponseEntity.status(errorCode.getStatus()).body(ApiResponse.fail(errorCode, errors));
    }

    /**
     * 없는 주소로 요청했을 때 처리
     * 예: /no-such-path -> 404 (전에는 마지막 안전망에 걸려 500이 나갔음)
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(NoResourceFoundException e) {
        ErrorCode errorCode = ErrorCode.NOT_FOUND;

        return ResponseEntity.status(errorCode.getStatus()).body(ApiResponse.fail(errorCode));
    }

    /**
     * 주소는 있는데 요청 방식(GET, POST 등)이 틀렸을 때 처리
     * 예: GET /auth/login -> 405
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotAllowed(HttpRequestMethodNotSupportedException e) {
        ErrorCode errorCode = ErrorCode.METHOD_NOT_ALLOWED;

        return ResponseEntity.status(errorCode.getStatus()).body(ApiResponse.fail(errorCode));
    }

    /**
     * 꼭 보내야 하는 주소 값(@RequestParam)이 빠졌을 때 처리
     * 예: /auth/check-email (email 없음) -> 400 + errors
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingParameter(MissingServletRequestParameterException e) {
        ErrorCode errorCode = ErrorCode.INVALID_INPUT;

        List<FieldErrorDetail> errors = List.of(new FieldErrorDetail(e.getParameterName(), "필수 값입니다."));
        return ResponseEntity.status(errorCode.getStatus()).body(ApiResponse.fail(errorCode, errors));
    }

    /**
     * 요청 본문의 형식(Content-Type)이 JSON이 아닐 때 처리
     * 예: text/plain으로 보낸 로그인 요청 -> 415
     */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnsupportedMediaType(HttpMediaTypeNotSupportedException e) {
        ErrorCode errorCode = ErrorCode.UNSUPPORTED_MEDIA_TYPE;
        return ResponseEntity.status(errorCode.getStatus()).body(ApiResponse.fail(errorCode));
    }
}
