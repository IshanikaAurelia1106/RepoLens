package com.repolens.exception;

import org.springframework.http.HttpStatus;

public class GithubIntegrationException extends ApiException {
    public GithubIntegrationException(HttpStatus status, String code, String message) {
        super(status, code, message);
    }

    public GithubIntegrationException(HttpStatus status, String code, String message, Throwable cause) {
        super(status, code, message, cause);
    }
}
