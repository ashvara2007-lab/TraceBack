
package com.traceback.traceback.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;

import org.springframework.validation.FieldError;

import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    // 400 - Validation errors
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationErrors(
            MethodArgumentNotValidException exception
    ) {

        Map<String, String> errors = new HashMap<>();

        for (FieldError error : exception.getBindingResult().getFieldErrors()) {
            errors.put(
                    error.getField(),
                    error.getDefaultMessage()
            );
        }

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(errors);
    }

    // 409 - Duplicate email
    @ExceptionHandler(DuplicateEmailException.class)
    public ResponseEntity<Map<String, String>> handleDuplicateEmail(
            DuplicateEmailException exception
    ) {

        return createResponse(
                HttpStatus.CONFLICT,
                exception.getMessage()
        );
    }

    // 404 - Lost Report or Found Item not found
    @ExceptionHandler(ReportNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleReportNotFound(
            ReportNotFoundException exception
    ) {

        return createResponse(
                HttpStatus.NOT_FOUND,
                exception.getMessage()
        );
    }

    // 401 - Invalid login credentials
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<Map<String, String>> handleBadCredentials(
            BadCredentialsException exception
    ) {

        return createResponse(
                HttpStatus.UNAUTHORIZED,
                "Invalid email or password"
        );
    }

    // 403 - User is not authorized to perform this action
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> handleAccessDenied(
            AccessDeniedException exception
    ) {

        return createResponse(
                HttpStatus.FORBIDDEN,
                exception.getMessage() != null
                        ? exception.getMessage()
                        : "You are not authorized to perform this action"
        );
    }

    // 400 - Invalid request data or business validation
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgument(
            IllegalArgumentException exception
    ) {

        String message = exception.getMessage() != null
                ? exception.getMessage()
                : "Invalid request";

        return createResponse(
                HttpStatus.BAD_REQUEST,
                message
        );
    }

    // 400 - Invalid JSON, including invalid enum values
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleInvalidRequestBody(
            HttpMessageNotReadableException exception
    ) {

        return createResponse(
                HttpStatus.BAD_REQUEST,
                "Invalid request body. Check the JSON format and ensure all enum values are valid."
        );
    }

    // 400 - Missing multipart request part
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<Map<String, String>> handleMissingRequestPart(
            MissingServletRequestPartException exception
    ) {

        return createResponse(
                HttpStatus.BAD_REQUEST,
                "Required request part is missing: " + exception.getRequestPartName()
        );
    }

    // 500 - Unexpected server error
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> handleGeneralException(
            Exception exception
    ) {

        // Log the actual exception for debugging
        exception.printStackTrace();

        return createResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred"
        );
    }

    // Common response builder
    private ResponseEntity<Map<String, String>> createResponse(
            HttpStatus status,
            String message
    ) {

        Map<String, String> response = new HashMap<>();

        response.put("message", message);

        return ResponseEntity
                .status(status)
                .body(response);
    }
}
