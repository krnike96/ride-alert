package com.ridealert.common.error;

public enum ErrorCode {
    VALIDATION_ERROR("validation-failed"),
    BAD_REQUEST("bad-request"),
    UNAUTHORIZED("unauthorized"),
    FORBIDDEN("forbidden"),
    NOT_FOUND("not-found"),
    CONFLICT("conflict"),
    RATE_LIMITED("rate-limited"),
    INTERNAL_ERROR("internal-error");

    private final String slug;

    ErrorCode(String slug) {
        this.slug = slug;
    }

    public String slug() {
        return slug;
    }
}
