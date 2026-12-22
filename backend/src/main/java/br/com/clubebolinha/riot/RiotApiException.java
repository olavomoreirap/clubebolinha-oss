package br.com.clubebolinha.riot;

import java.time.Duration;
import org.springframework.http.HttpStatus;

public class RiotApiException extends RuntimeException {

    private final HttpStatus status;
    private final Duration retryAfter;

    public RiotApiException(HttpStatus status, String message) {
        this(status, message, null, null);
    }

    public RiotApiException(HttpStatus status, String message, Throwable cause) {
        this(status, message, cause, null);
    }

    /** retryAfter: o Retry-After que a Riot mandou num 429 (null se não mandou). */
    public RiotApiException(HttpStatus status, String message, Throwable cause, Duration retryAfter) {
        super(message, cause);
        this.status = status;
        this.retryAfter = retryAfter;
    }

    public HttpStatus status() {
        return status;
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}
