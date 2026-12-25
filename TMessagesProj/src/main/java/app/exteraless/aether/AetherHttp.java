package app.exteraless.aether;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.telegram.messenger.FileLog;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.function.LongSupplier;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okio.BufferedSource;

/**
 * Blocking HTTP layer for Aether Native: signs every request and drops every answer it can't verify.
 * Never call it from the UI thread.
 */
final class AetherHttp {

    /** Nothing arrived, or it can't be trusted. */
    static final String NETWORK = "network";
    /** The key of this phone can't sign, so nothing was sent. Trying again rarely helps. */
    static final String KEY = "key";
    /** The server signed something that isn't an answer. No code of the contract. */
    static final String BROKEN = "broken";

    private static final String VERSION_PREFIX = "/native/v1";
    private static final MediaType JSON = MediaType.get("application/json");
    private static final long MAX_ANSWER_BYTES = 4 * 1024 * 1024;

    /** Who signs. */
    static final class Signer {
        /** Empty while registering. */
        final String deviceId;
        final PrivateKey key;

        Signer(String deviceId, PrivateKey key) {
            this.deviceId = deviceId;
            this.key = key;
        }
    }

    static final class Answer {
        /** HTTP status, or 0 for {@link #NETWORK} and {@link #KEY}. */
        final int status;
        /** Null on success. */
        final String code;
        /** Null on failure. */
        final JsonObject data;
        /** Null on success and when the server didn't explain the failure. */
        final JsonObject error;

        private Answer(int status, String code, JsonObject data, JsonObject error) {
            this.status = status;
            this.code = code;
            this.data = data;
            this.error = error;
        }

        private static Answer network() {
            return new Answer(0, NETWORK, null, null);
        }

        boolean isSuccessful() {
            return data != null;
        }
    }

    private final AetherConfig config;
    private final String userAgent;
    private final OkHttpClient client;
    private final LongSupplier clockSeconds;
    /** How far the server's clock is ahead of this phone's. */
    private volatile long clockOffset;

    AetherHttp(AetherConfig config, String userAgent, OkHttpClient client, LongSupplier clockSeconds) {
        this.config = config;
        this.userAgent = userAgent;
        // OkHttp would repeat a request with the nonce the server has already seen
        this.client = client.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .build();
        this.clockSeconds = clockSeconds;
    }

    /**
     * @param path starts with "/", without the version prefix
     * @param body null for none
     */
    Answer send(String method, String path, JsonObject body, Signer signer) {
        boolean repeated = false;
        boolean clockCorrected = false;
        while (true) {
            Answer answer;
            try {
                answer = sendOnce(method, path, body, signer);
            } catch (InterruptedIOException e) {
                // A timeout: the person has waited long enough
                return Answer.network();
            } catch (IOException e) {
                if (repeated) {
                    return Answer.network();
                }
                repeated = true;
                continue;
            } catch (GeneralSecurityException e) {
                Throwable reason = e.getCause() != null ? e.getCause() : e;
                FileLog.e("aether: can't sign: " + reason.getClass().getName());
                return new Answer(0, KEY, null, null);
            }
            if (!clockCorrected && "clock_skew".equals(answer.code) && correctClock(answer.error)) {
                clockCorrected = true;
                continue;
            }
            return answer;
        }
    }

    /** Unix seconds by the server's clock, as far as it is known. */
    long now() {
        return clockSeconds.getAsLong() + clockOffset;
    }

    private boolean correctClock(JsonObject error) {
        JsonElement serverTime = error.get("server_time");
        if (serverTime == null || !serverTime.isJsonPrimitive() || !serverTime.getAsJsonPrimitive().isNumber()) {
            return false;
        }
        clockOffset = serverTime.getAsLong() - clockSeconds.getAsLong();
        return true;
    }

    private Answer sendOnce(String method, String path, JsonObject body, Signer signer)
            throws IOException, GeneralSecurityException {
        byte[] bytes = body != null ? body.toString().getBytes(StandardCharsets.UTF_8) : new byte[0];
        HttpUrl url = HttpUrl.get(config.origin + VERSION_PREFIX + path);
        // Taken from the URL, because OkHttp may have escaped something
        String signedPath = url.encodedQuery() != null ? url.encodedPath() + "?" + url.encodedQuery() : url.encodedPath();
        String time = String.valueOf(now());
        String nonce = AetherSigner.newNonce();
        Request request = new Request.Builder()
                .url(url)
                .method(method, body != null ? RequestBody.create(bytes, JSON) : null)
                .header("User-Agent", userAgent)
                .header("X-Native-Key", signer.deviceId)
                .header("X-Native-Time", time)
                .header("X-Native-Nonce", nonce)
                .header("X-Native-Signature", AetherSigner.sign(signer.key,
                        AetherSigner.requestString(method, signedPath, bytes, time, nonce, signer.deviceId)))
                .build();
        try (Response response = client.newCall(request).execute()) {
            BufferedSource source = response.body().source();
            if (source.request(MAX_ANSWER_BYTES + 1)) {
                return Answer.network();
            }
            byte[] answer = source.readByteArray();
            if (!isSignedByServer(response, signedPath, nonce, answer)) {
                return Answer.network();
            }
            return read(response, answer);
        }
    }

    private boolean isSignedByServer(Response response, String path, String nonce, byte[] body) {
        String kid = response.header("X-Native-Server-Key");
        PublicKey key = kid != null ? config.serverKeys.get(kid) : null;
        return key != null && AetherSigner.verify(key, AetherSigner.answerString(response.code(), path, nonce, body),
                response.header("X-Native-Server-Signature"));
    }

    private static Answer read(Response response, byte[] bytes) {
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
        } catch (RuntimeException e) {
            return Answer.network();
        }
        if (!parsed.isJsonObject()) {
            return Answer.network();
        }
        JsonObject body = parsed.getAsJsonObject();
        JsonElement ok = body.get("ok");
        boolean successful = ok != null && ok.isJsonPrimitive() && ok.getAsBoolean();
        if (successful && response.isSuccessful() && body.get("data") instanceof JsonObject) {
            return new Answer(response.code(), null, body.getAsJsonObject("data"), null);
        }
        if (!successful && body.get("error") instanceof JsonObject) {
            JsonObject error = body.getAsJsonObject("error");
            JsonElement code = error.get("code");
            return new Answer(response.code(), code != null && code.isJsonPrimitive() ? code.getAsString() : BROKEN, null, error);
        }
        return new Answer(response.code(), BROKEN, null, null);
    }
}
