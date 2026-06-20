package com.mqf.personalplanning.common.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Map;
import java.util.UUID;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<Void>> handleMethodArgumentNotValid(MethodArgumentNotValidException exception) {
        Map<String, String> fieldErrors = FieldErrorMap.ordered();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage())
        );

        return error(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "Request validation failed", fieldErrors);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiResponse<Void>> handleHttpMessageNotReadable() {
        return error(
                HttpStatus.BAD_REQUEST,
                ErrorCode.VALIDATION_FAILED,
                "Malformed request body",
                FieldErrorMap.empty()
        );
    }

    @ExceptionHandler({
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class
    })
    ResponseEntity<ApiResponse<Void>> handleRequestConversionFailure() {
        return error(
                HttpStatus.BAD_REQUEST,
                ErrorCode.VALIDATION_FAILED,
                "Invalid request value",
                FieldErrorMap.empty()
        );
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiResponse<Void>> handleApiException(ApiException exception) {
        return error(exception.status(), exception.errorCode(), exception.getMessage(), FieldErrorMap.empty());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiResponse<Void>> handleDataIntegrityViolation() {
        return error(HttpStatus.CONFLICT, ErrorCode.CONFLICT, "Database constraint violation", FieldErrorMap.empty());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> handleException(Exception exception) {
        String debugId = UUID.randomUUID().toString();
        LOGGER.error("Unhandled exception debugId={}", debugId, exception);
        return error(
                HttpStatus.INTERNAL_SERVER_ERROR,
                ErrorCode.INTERNAL_ERROR,
                "Internal server error",
                FieldErrorMap.empty(),
                debugId
        );
    }

    private ResponseEntity<ApiResponse<Void>> error(
            HttpStatus status,
            ErrorCode errorCode,
            String message,
            Map<String, String> fieldErrors
    ) {
        return error(status, errorCode, message, fieldErrors, UUID.randomUUID().toString());
    }

    private ResponseEntity<ApiResponse<Void>> error(
            HttpStatus status,
            ErrorCode errorCode,
            String message,
            Map<String, String> fieldErrors,
            String debugId
    ) {
        ApiError error = new ApiError(errorCode.name(), message, debugId, fieldErrors);
        return ResponseEntity.status(status).body(ApiResponse.error(error));
    }
}
