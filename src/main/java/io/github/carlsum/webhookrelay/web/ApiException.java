package io.github.carlsum.webhookrelay.web;

import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

/** An error to return to the API client, rendered as an RFC 9457 problem detail. */
public class ApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final HttpStatus status;
    private final transient HttpHeaders headers;

    private ApiException(HttpStatus status, String detail, HttpHeaders headers) {
        super(detail);
        this.status = status;
        this.headers = headers;
    }

    public static ApiException badRequest(String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, detail, HttpHeaders.EMPTY);
    }

    public static ApiException notFound(String detail) {
        return new ApiException(HttpStatus.NOT_FOUND, detail, HttpHeaders.EMPTY);
    }

    public static ApiException conflict(String detail) {
        return new ApiException(HttpStatus.CONFLICT, detail, HttpHeaders.EMPTY);
    }

    public static ApiException unauthorized() {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        return new ApiException(
                HttpStatus.UNAUTHORIZED, "Send a valid API key in the header 'Authorization: Bearer <key>'.", headers);
    }

    public static ApiException tooManyRequests(Duration retryAfter) {
        long seconds = Math.max(1, (retryAfter.toMillis() + 999) / 1000);
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
        return new ApiException(
                HttpStatus.TOO_MANY_REQUESTS, "Rate limit exceeded. Retry in " + seconds + " second(s).", headers);
    }

    public HttpStatus status() {
        return status;
    }

    public HttpHeaders headers() {
        return headers;
    }
}
