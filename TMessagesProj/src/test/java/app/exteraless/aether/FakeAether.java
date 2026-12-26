package app.exteraless.aether;

import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.InterruptedIOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.function.LongSupplier;

import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

/** Answers from a queue as Aether would, signed with the key of vectors.json, and records what was asked. */
final class FakeAether {

    // One published test key signs as the device and as the server
    static final String KID = "test1";
    static final String PUBLIC_KEY = key("public_spki");

    private interface Handler {
        Response handle(Request request) throws IOException;
    }

    final List<Request> requests = new ArrayList<>();
    private final ArrayDeque<Handler> answers = new ArrayDeque<>();

    private static String key(String name) {
        try (Reader reader = new InputStreamReader(
                FakeAether.class.getResourceAsStream("vectors.json"), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("key").get(name).getAsString();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    static PrivateKey privateKey() {
        try {
            return KeyFactory.getInstance("EC").generatePrivate(
                    new PKCS8EncodedKeySpec(Base64.getDecoder().decode(key("private_pkcs8"))));
        } catch (GeneralSecurityException e) {
            throw new AssertionError(e);
        }
    }

    static PublicKey publicKey() {
        try {
            return AetherSigner.parsePublicKey(PUBLIC_KEY);
        } catch (GeneralSecurityException e) {
            throw new AssertionError(e);
        }
    }

    FakeAether answer(int status, String body, String... headers) {
        return add(status, body, KID, null, headers);
    }

    FakeAether answerUnsigned(int status, String body) {
        return add(status, body, null, null);
    }

    FakeAether answerSignedBy(String kid, int status, String body) {
        return add(status, body, kid, null);
    }

    FakeAether answerForAnotherNonce(int status, String body) {
        return add(status, body, KID, "AAECAwQFBgcICQoLDA0ODw");
    }

    FakeAether fail(IOException error) {
        answers.add(request -> {
            throw error;
        });
        return this;
    }

    private FakeAether add(int status, String body, String kid, String otherNonce, String... headers) {
        answers.add(request -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            Response.Builder response = new Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(status)
                    .message("test")
                    .body(ResponseBody.create(bytes, MediaType.get("application/json")));
            for (int i = 0; i < headers.length; i += 2) {
                response.header(headers[i], headers[i + 1]);
            }
            if (kid != null) {
                String nonce = otherNonce != null ? otherNonce : request.header("X-Native-Nonce");
                String signed = AetherSigner.answerString(status, pathOf(request), nonce, bytes);
                response.header("X-Native-Server-Key", kid);
                try {
                    response.header("X-Native-Server-Signature", AetherSigner.sign(privateKey(), signed));
                } catch (GeneralSecurityException e) {
                    throw new AssertionError(e);
                }
            }
            return response.build();
        });
        return this;
    }

    /** Drops the answers that nobody asked for. */
    void clearAnswers() {
        answers.clear();
    }

    static String pathOf(Request request) {
        String query = request.url().encodedQuery();
        return request.url().encodedPath() + (query != null ? "?" + query : "");
    }

    /** The body of a request as it was sent; empty when it had none. */
    String body(int index) {
        try {
            Buffer buffer = new Buffer();
            if (requests.get(index).body() != null) {
                requests.get(index).body().writeTo(buffer);
            }
            return buffer.readUtf8();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    AetherHttp http(LongSupplier clock) {
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(this::intercept).build();
        AetherConfig config = AetherConfig.parse("https://aether.test", "aetherBot", KID + ":" + PUBLIC_KEY);
        return new AetherHttp(config, "Mauve/1.0.0 (10200; Android 34)", client, clock);
    }

    /** Repeats and follows redirects as OkHttp does below an interceptor, unless the client forbids it. */
    private Response intercept(Interceptor.Chain chain) throws IOException {
        Response response;
        try {
            response = handle(chain.request());
        } catch (InterruptedIOException e) {
            throw e;
        } catch (IOException e) {
            if (!chain.getRetryOnConnectionFailure()) {
                throw e;
            }
            response = handle(chain.request());
        }
        if (response.code() == 302 && chain.getFollowRedirects()) {
            return handle(chain.request().newBuilder().url(response.header("Location")).build());
        }
        return response;
    }

    private Response handle(Request request) throws IOException {
        requests.add(request);
        return answers.remove().handle(request);
    }
}
