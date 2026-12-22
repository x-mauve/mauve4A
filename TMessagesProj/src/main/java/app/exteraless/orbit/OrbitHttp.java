package app.exteraless.orbit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;

/**
 * Blocking HTTP layer for the Orbit API: error bodies, ETags and retries.
 * Never call it from the UI thread.
 */
final class OrbitHttp {

    static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private static final int MAX_ATTEMPTS = 5;
    private static final long MAX_BACKOFF = TimeUnit.MINUTES.toMillis(5);

    /** How long a request may keep trying before the caller gets the failure. */
    enum Retry {
        /** Somebody is waiting on the screen, or the request is not safe to repeat. */
        NONE(5),
        /** Background work that is safe to repeat. */
        BACKGROUND(300);

        final long maxWaitSeconds;

        Retry(long maxWaitSeconds) {
            this.maxWaitSeconds = maxWaitSeconds;
        }
    }

    interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    static final class Response {
        /** HTTP status, or 0 when no answer was received. */
        final int status;
        /** Stable error code from the body, or null. */
        final String code;
        final JsonObject body;
        final String etag;
        final String requestId;
        final long retryAfterSeconds;

        Response(int status, String code, JsonObject body, String etag, String requestId, long retryAfterSeconds) {
            this.status = status;
            this.code = code;
            this.body = body;
            this.etag = etag;
            this.requestId = requestId;
            this.retryAfterSeconds = retryAfterSeconds;
        }

        static Response failure(String code) {
            return new Response(0, code, null, null, null, -1);
        }

        boolean isSuccessful() {
            return status >= 200 && status < 300;
        }

        boolean isNotModified() {
            return status == 304;
        }

        boolean is(int status) {
            return this.status == status;
        }

        @Override
        public String toString() {
            return status + (code != null ? " " + code : "") + (requestId != null ? " [" + requestId + "]" : "");
        }
    }

    private final String baseUrl;
    private final String userAgent;
    private final OkHttpClient client;
    private final Sleeper sleeper;
    private final Random random = new Random();

    OrbitHttp(String baseUrl, String userAgent, OkHttpClient client, Sleeper sleeper) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.userAgent = userAgent;
        this.client = client;
        this.sleeper = sleeper;
    }

    Request.Builder request(String path) {
        return new Request.Builder().url(baseUrl + path).header("User-Agent", userAgent);
    }

    static RequestBody body(JsonObject json) {
        return RequestBody.create(json.toString(), JSON);
    }

    static RequestBody emptyBody() {
        return RequestBody.create(new byte[0], null);
    }

    Response send(Request request, Retry retry) {
        boolean waitedForLimit = false;
        for (int attempt = 1; ; attempt++) {
            Response response = sendOnce(request);
            long delay;
            if (response.status == 429) {
                if (waitedForLimit || response.retryAfterSeconds < 0 || response.retryAfterSeconds > retry.maxWaitSeconds) {
                    return response;
                }
                waitedForLimit = true;
                delay = TimeUnit.SECONDS.toMillis(response.retryAfterSeconds);
            } else if (retry == Retry.BACKGROUND && attempt < MAX_ATTEMPTS && isTemporary(response)) {
                delay = backoff(attempt);
            } else {
                return response;
            }
            try {
                sleeper.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return response;
            }
        }
    }

    // A disabled module answers 503 too, but it won't come back within a retry
    private static boolean isTemporary(Response response) {
        return response.status == 0 || response.status == 500
                || response.status == 503 && !"module_disabled".equals(response.code);
    }

    private long backoff(int attempt) {
        long base = Math.min(1000L << (attempt - 1), MAX_BACKOFF);
        return (long) (base * (0.8 + random.nextDouble() * 0.4));
    }

    private Response sendOnce(Request request) {
        try (okhttp3.Response response = client.newCall(request).execute()) {
            JsonObject body = parseObject(response.body().string());
            String code = null;
            if (body != null && body.get("error") instanceof JsonObject) {
                JsonElement value = body.getAsJsonObject("error").get("code");
                code = value != null && value.isJsonPrimitive() ? value.getAsString() : null;
            }
            return new Response(response.code(), code, body, response.header("ETag"),
                    response.header("X-Request-Id"), parseSeconds(response.header("Retry-After")));
        } catch (IOException e) {
            return Response.failure("network");
        }
    }

    private static JsonObject parseObject(String text) {
        try {
            JsonElement element = JsonParser.parseString(text);
            return element.isJsonObject() ? element.getAsJsonObject() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static long parseSeconds(String value) {
        try {
            return value == null ? -1 : Math.max(0, Long.parseLong(value.trim()));
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
