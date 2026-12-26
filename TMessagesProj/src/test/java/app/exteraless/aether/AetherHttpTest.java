package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;

import org.junit.Test;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

import okhttp3.Request;

public class AetherHttpTest {

    private static final String OK = "{\"ok\":true,\"data\":{\"device_id\":\"d\",\"state\":\"active\"}}";
    private static final String REVOKED = "{\"ok\":false,\"error\":{\"code\":\"device_state\",\"message\":\"\",\"state\":\"revoked\"}}";
    private static final String SKEW = "{\"ok\":false,\"error\":{\"code\":\"clock_skew\",\"message\":\"\",\"server_time\":1764640000}}";

    private long now = 1764633600L;
    private final FakeAether server = new FakeAether();
    private final AetherHttp http = server.http(() -> now);
    private final AetherHttp.Signer signer = new AetherHttp.Signer("d1", FakeAether.privateKey());

    private AetherHttp.Answer self() {
        return http.send("GET", "/devices/self", null, signer);
    }

    private String nonce(int index) {
        return server.requests.get(index).header("X-Native-Nonce");
    }

    private void assertNetwork(AetherHttp.Answer answer) {
        assertFalse(answer.isSuccessful());
        assertEquals(0, answer.status);
        assertEquals("network", answer.code);
        assertNull(answer.data);
        assertNull(answer.error);
    }

    private void assertSigned(Request request, String method, String path, String body, String deviceId) {
        assertTrue(AetherSigner.verify(FakeAether.publicKey(), AetherSigner.requestString(method, path,
                body.getBytes(StandardCharsets.UTF_8), request.header("X-Native-Time"),
                request.header("X-Native-Nonce"), deviceId), request.header("X-Native-Signature")));
    }

    @Test
    public void signsWhatItSends() {
        server.answer(200, OK);
        AetherHttp.Answer answer = self();
        assertTrue(answer.isSuccessful());
        assertEquals("active", answer.data.get("state").getAsString());
        assertNull(answer.code);
        assertNull(answer.error);
        Request request = server.requests.get(0);
        assertEquals("GET", request.method());
        assertEquals("https://aether.test/native/v1/devices/self", request.url().toString());
        assertEquals("Mauve/1.0.0 (10200; Android 34)", request.header("User-Agent"));
        assertEquals("d1", request.header("X-Native-Key"));
        assertEquals("1764633600", request.header("X-Native-Time"));
        assertSigned(request, "GET", "/native/v1/devices/self", "", "d1");
    }

    @Test
    public void signsTheBodyItSends() {
        server.answer(200, OK);
        JsonObject body = new JsonObject();
        body.addProperty("cursor", "курсор<&>");
        assertTrue(http.send("POST", "/sync", body, signer).isSuccessful());
        assertEquals("{\"cursor\":\"курсор<&>\"}", server.body(0));
        assertEquals("POST", server.requests.get(0).method());
        assertSigned(server.requests.get(0), "POST", "/native/v1/sync", server.body(0), "d1");
    }

    @Test
    public void sendsAnEmptyKeyWhileRegistering() {
        server.answer(200, OK);
        assertTrue(http.send("POST", "/devices", new JsonObject(), new AetherHttp.Signer("", FakeAether.privateKey())).isSuccessful());
        assertEquals("", server.requests.get(0).header("X-Native-Key"));
        assertSigned(server.requests.get(0), "POST", "/native/v1/devices", "{}", "");
    }

    @Test
    public void trustsNothingItCannotVerify() {
        server.answerUnsigned(200, OK).answerSignedBy("unknown", 200, OK).answerForAnotherNonce(200, OK)
                .answerUnsigned(403, REVOKED);
        for (int i = 0; i < 4; i++) {
            assertNetwork(self());
        }
        assertEquals(4, server.requests.size());
    }

    @Test
    public void readsAHotelPageAsNoConnection() {
        server.answerUnsigned(200, "<html>Welcome to our hotel</html>");
        assertNetwork(self());
    }

    @Test
    public void readsARefusal() {
        server.answer(403, "{\"ok\":false,\"error\":{\"code\":\"device_state\",\"message\":\"m\",\"state\":\"no_connection\",\"link\":\"https://t.me/aetherBot?start=guide\"}}");
        AetherHttp.Answer answer = self();
        assertFalse(answer.isSuccessful());
        assertEquals(403, answer.status);
        assertEquals("device_state", answer.code);
        assertNull(answer.data);
        assertEquals("no_connection", answer.error.get("state").getAsString());
        assertEquals("https://t.me/aetherBot?start=guide", answer.error.get("link").getAsString());
    }

    @Test
    public void correctsTheClockOnceAndRemembers() {
        server.answer(401, SKEW).answer(200, OK).answer(200, OK);
        assertTrue(self().isSuccessful());
        assertEquals("1764640000", server.requests.get(1).header("X-Native-Time"));
        assertNotEquals(nonce(0), nonce(1));
        now += 300;
        assertEquals(1764640300, http.now());
        assertTrue(self().isSuccessful());
        assertEquals("1764640300", server.requests.get(2).header("X-Native-Time"));
        assertEquals(3, server.requests.size());
    }

    @Test
    public void givesUpWhenTheClockIsStillWrong() {
        server.answer(401, SKEW).answer(401, SKEW);
        AetherHttp.Answer answer = self();
        assertEquals("clock_skew", answer.code);
        assertEquals(401, answer.status);
        assertEquals(2, server.requests.size());
    }

    @Test
    public void repeatsOnceWithANewNonce() {
        server.fail(new IOException()).answer(200, OK);
        assertTrue(self().isSuccessful());
        assertEquals(2, server.requests.size());
        assertNotEquals(nonce(0), nonce(1));
    }

    @Test
    public void givesUpWhenTheRepeatFailsToo() {
        server.fail(new IOException()).fail(new IOException());
        assertNetwork(self());
        assertEquals(2, server.requests.size());
    }

    @Test
    public void doesNotRepeatAfterATimeout() {
        server.fail(new SocketTimeoutException());
        assertNetwork(self());
        assertEquals(1, server.requests.size());
    }

    @Test
    public void saysWhenTheKeyCannotSign() {
        AetherHttp.Answer answer = http.send("GET", "/devices/self", null, new AetherHttp.Signer("d1", null));
        assertFalse(answer.isSuccessful());
        assertEquals("key", answer.code);
        assertTrue(server.requests.isEmpty());
    }

    @Test
    public void doesNotFollowRedirects() {
        server.answer(302, "{\"ok\":false,\"error\":{\"code\":\"moved\",\"message\":\"\"}}", "Location", "https://other.test/")
                .answer(200, OK);
        assertFalse(self().isSuccessful());
        assertEquals(1, server.requests.size());
    }

    @Test
    public void survivesAnAnswerThatIsNotJson() {
        server.answer(200, "<html>");
        assertNetwork(self());
    }

    @Test
    public void refusesAnAnswerThatIsTooBig() {
        server.answer(200, "{\"ok\":true,\"data\":{\"text\":\"" + "a".repeat(4 * 1024 * 1024) + "\"}}");
        assertNetwork(self());
    }
}
