package com.promote.common;

import org.springframework.http.HttpStatus;

/** A business-rule failure that maps to an HTTP status and a user-readable message. */
public class ApiException extends RuntimeException {
    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() { return status; }

    public static ApiException notFound(String what) { return new ApiException(HttpStatus.NOT_FOUND, what + " not found"); }
    public static ApiException conflict(String msg) { return new ApiException(HttpStatus.CONFLICT, msg); }
    public static ApiException forbidden(String msg) { return new ApiException(HttpStatus.FORBIDDEN, msg); }
    public static ApiException unprocessable(String msg) { return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, msg); }
}
