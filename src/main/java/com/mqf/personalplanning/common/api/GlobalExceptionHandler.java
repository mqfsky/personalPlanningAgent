package com.mqf.personalplanning.common.api;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;
import java.util.UUID;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<Void>> handleMethodArgumentNotValid(MethodArgumentNotValidException exception) {
        Map<String, String> fieldErrors = FieldErrorMap.ordered();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage())
        );

        return error(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "Request validation failed", fieldErrors);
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
    ResponseEntity<ApiResponse<Void>> handleException() {
        return error(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR, "Internal server error", FieldErrorMap.empty());
    }

    private ResponseEntity<ApiResponse<Void>> error(
            HttpStatus status,
            ErrorCode errorCode,
            String message,
            Map<String, String> fieldErrors
    ) {
        ApiError error = new ApiError(errorCode.name(), message, UUID.randomUUID().toString(), fieldErrors);
        return ResponseEntity.status(status).body(ApiResponse.error(error));
    }
}
