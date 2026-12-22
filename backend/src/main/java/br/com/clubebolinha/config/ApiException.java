package br.com.clubebolinha.config;

import org.springframework.http.HttpStatus;

/** Erro de negócio com status HTTP; vira ProblemDetail no ApiExceptionHandler. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
