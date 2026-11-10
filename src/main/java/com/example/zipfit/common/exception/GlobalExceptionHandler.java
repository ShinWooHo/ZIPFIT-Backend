package com.example.zipfit.common.exception;

import com.example.zipfit.common.response.ApiResponse;
import com.example.zipfit.common.response.FieldErrorDetail;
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
}
