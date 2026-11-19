package com.haksapick.common;

import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import jakarta.validation.ConstraintViolationException;
import org.springframework.core.MethodParameter;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.server.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.ErrorResponse;

@RestControllerAdvice
public class ApiResponses implements ResponseBodyAdvice<Object> {
    private final ApiResponseAdapter adapter;
    public ApiResponses(ApiResponseAdapter adapter) { this.adapter = adapter; }
    public boolean supports(MethodParameter method, Class<? extends HttpMessageConverter<?>> converter) {
        return !method.getContainingClass().equals(ApiResponses.class)
            && !SseEmitter.class.equals(method.getParameterType());
    }
    public Object beforeBodyWrite(Object body, MethodParameter method, MediaType media,
            Class<? extends HttpMessageConverter<?>> converter, ServerHttpRequest request, ServerHttpResponse response) {
        if (MediaType.TEXT_EVENT_STREAM.includes(media) || body instanceof SseEmitter) return body;
        return adapter.success(body);
    }
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> error(Exception failure) {
        HttpStatusCode status = failure instanceof ErrorResponse error ? error.getStatusCode()
            : failure instanceof ConstraintViolationException
                || failure instanceof org.springframework.beans.TypeMismatchException
                || failure instanceof HttpMessageNotReadableException ? HttpStatus.BAD_REQUEST : HttpStatus.INTERNAL_SERVER_ERROR;
        String code = switch (status.value()) {
            case 400 -> "INVALID_REQUEST"; case 401 -> "UNAUTHORIZED"; case 403 -> "FORBIDDEN";
            case 404 -> "NOT_FOUND"; case 405 -> "METHOD_NOT_ALLOWED"; default -> "INTERNAL_ERROR";
        };
        String message = switch (status.value()) {
            case 400 -> "The request is invalid."; case 401 -> "A valid Bearer token is required.";
            case 403 -> "Access is denied."; case 404 -> "The requested resource was not found.";
            case 405 -> "The method is not allowed."; default -> "An internal error occurred.";
        };
        return ResponseEntity.status(status).body(adapter.error(code, message));
    }
}
