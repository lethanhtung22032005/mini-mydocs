package com.minimydocs.common;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Đổi mọi lỗi từ tầng web thành ApiError. Lỗi ở filter bảo mật do SecurityConfig xử lý. */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiError> business(ApiException e) {
        return error(e.getCode(), e.getDetails());
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiError> accessDenied(AccessDeniedException e) {
        return error(ErrorCode.FORBIDDEN, null);
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ApiError> unauthenticated(AuthenticationException e) {
        return error(ErrorCode.UNAUTHORIZED, null);
    }

    /** Upload không phải multipart (hoặc multipart hỏng): lỗi của client, không phải lỗi máy chủ. */
    @ExceptionHandler(MultipartException.class)
    ResponseEntity<ApiError> badMultipart(MultipartException e) {
        return error(ErrorCode.BAD_REQUEST, null);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception e, HttpServletResponse response) {
        // đang gửi dở mà ghi lỗi: client đã ngắt (dừng dòng trả lời, hủy tải file), không còn ai để trả lời
        if (e instanceof IOException && response.isCommitted()) {
            log.debug("Client đã ngắt kết nối");
            return null;
        }
        log.error("Lỗi không xử lý được: {}", describe(e));
        return error(ErrorCode.INTERNAL_ERROR, null);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var details = new LinkedHashMap<String, String>();
        for (var error : e.getBindingResult().getAllErrors()) {
            var name = error instanceof FieldError f ? f.getField() : error.getObjectName();
            add(details, name, error);
        }
        return validation(details);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (e.isForReturnValue()) {
            return handleExceptionInternal(e, null, headers, status, request);
        }
        var details = new LinkedHashMap<String, String>();
        for (var result : e.getParameterValidationResults()) {
            for (var error : result.getResolvableErrors()) {
                var name = error instanceof FieldError f
                        ? f.getField()
                        : result.getMethodParameter().getParameterName();
                add(details, name, error);
            }
        }
        return validation(details);
    }

    /** Điểm chung cho các lỗi có sẵn của Spring MVC: giữ mã HTTP và header, thay body. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception e, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var code = switch (status.value()) {
            case 404 -> ErrorCode.NOT_FOUND;
            case 405 -> ErrorCode.METHOD_NOT_ALLOWED;
            case 413 -> ErrorCode.FILE_TOO_LARGE;
            case 415 -> ErrorCode.UNSUPPORTED_MEDIA_TYPE;
            default -> status.is5xxServerError() ? ErrorCode.INTERNAL_ERROR : ErrorCode.BAD_REQUEST;
        };
        if (status.is5xxServerError()) {
            log.error("Lỗi máy chủ: {}", describe(e));
        }
        return ResponseEntity.status(status).headers(headers).body(ApiError.of(code, null));
    }

    private static void add(Map<String, String> details, String name, MessageSourceResolvable error) {
        details.merge(name, String.valueOf(error.getDefaultMessage()), (a, b) -> a + "; " + b);
    }

    private static ResponseEntity<Object> validation(Map<String, String> details) {
        return ResponseEntity.badRequest().body(ApiError.of(ErrorCode.VALIDATION_ERROR, details));
    }

    private static ResponseEntity<ApiError> error(ErrorCode code, Map<String, ?> details) {
        // nêu rõ JSON: client mở dòng SSE chỉ Accept text/event-stream vẫn phải nhận đúng mã lỗi
        return ResponseEntity.status(code.getStatus()).contentType(MediaType.APPLICATION_JSON)
                .body(ApiError.of(code, details));
    }

    /** Chỉ ghi loại lỗi và vị trí: message của exception có thể chứa dữ liệu người dùng (NFR-SEC-07). */
    public static String describe(Throwable e) {
        var text = new StringBuilder();
        for (var cause = e; cause != null; cause = cause.getCause()) {
            text.append(cause.getClass().getName());
            for (var frame : cause.getStackTrace()) {
                text.append("\n\tat ").append(frame);
            }
            if (cause.getCause() != null) {
                text.append("\nCaused by: ");
            }
        }
        return text.toString();
    }
}
