package com.nhajc.server.common.exception;

import com.nhajc.server.storage.exception.ObjectStorageException;
import com.nhajc.server.common.logging.ApiRequestLog;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.validation.method.ParameterErrors;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    @ExceptionHandler(ObjectStorageException.class)
    public ResponseEntity<ProblemDetail> handleObjectStorageFailure(
            ObjectStorageException exception, HttpServletRequest request) {
        ApiRequestLog.failure(request, HttpStatus.SERVICE_UNAVAILABLE, "Object storage unavailable", exception);
        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(
                        HttpStatus.SERVICE_UNAVAILABLE, "File storage is temporarily unavailable. Please try again.");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(problem);
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ProblemDetail> handleMalformedMultipart(
            MultipartException exception, HttpServletRequest request) {
        ApiRequestLog.failure(request, HttpStatus.BAD_REQUEST, "Invalid multipart/form-data body", exception);
        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid multipart/form-data body.");
        return ResponseEntity.badRequest().body(problem);
    }

    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
            MaxUploadSizeExceededException exception,
            org.springframework.http.HttpHeaders headers,
            org.springframework.http.HttpStatusCode status,
            org.springframework.web.context.request.WebRequest request) {
        return handleExceptionInternal(
                exception,
                ProblemDetail.forStatusAndDetail(
                        HttpStatus.CONTENT_TOO_LARGE, "Upload exceeds the configured multipart size limit."),
                headers,
                HttpStatus.CONTENT_TOO_LARGE,
                request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (request instanceof ServletWebRequest servletRequest) {
            String reason;
            if (exception instanceof MethodArgumentNotValidException validation) {
                String fields = validation.getBindingResult().getFieldErrors().stream()
                        .map(error -> error.getField()).distinct().sorted()
                        .collect(java.util.stream.Collectors.joining(","));
                reason = "Validation failed for fields: " + fields;
            } else if (exception instanceof HandlerMethodValidationException validation) {
                String fields = validation.getParameterValidationResults().stream()
                        .flatMap(result -> {
                            if (result instanceof ParameterErrors errors) {
                                return errors.getFieldErrors().stream().map(error -> error.getField());
                            }
                            String parameter = result.getMethodParameter().getParameterName();
                            return java.util.stream.Stream.of(parameter == null ? "parameter" : parameter);
                        }).distinct().sorted().collect(java.util.stream.Collectors.joining(","));
                reason = "Validation failed for fields: " + fields;
            } else if (exception instanceof ResponseStatusException rejected) {
                reason = rejected.getReason();
            } else {
                // Parser/type mismatch messages can contain request data. Log the type, not their message.
                reason = status.is5xxServerError() ? "Server request handling failed" : "Invalid HTTP request";
            }
            ApiRequestLog.failure(servletRequest.getRequest(), status, reason, exception);
        }
        return super.handleExceptionInternal(exception, body, headers, status, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpectedFailure(Exception exception, HttpServletRequest request) {
        ApiRequestLog.failure(request, HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected API failure", exception);
        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(
                        HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred. Please try again.");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(problem);
    }
}
