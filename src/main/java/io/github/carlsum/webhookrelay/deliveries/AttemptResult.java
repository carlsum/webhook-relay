package io.github.carlsum.webhookrelay.deliveries;

/**
 * The outcome of sending one webhook.
 *
 * @param permanent the failure cannot be fixed by retrying (the destination was rejected, say)
 */
record AttemptResult(
        boolean succeeded, boolean permanent, Integer statusCode, String error, String responseBody, int durationMs) {

    static AttemptResult response(int statusCode, String responseBody, int durationMs) {
        boolean succeeded = statusCode >= 200 && statusCode < 300;
        String error = succeeded ? null : "The endpoint responded with HTTP " + statusCode + ".";
        return new AttemptResult(succeeded, false, statusCode, error, responseBody, durationMs);
    }

    static AttemptResult error(String error, boolean permanent, int durationMs) {
        return new AttemptResult(false, permanent, null, error, null, durationMs);
    }
}
