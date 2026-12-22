package app.exteraless.orbit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class OrbitHttpTest {

    private static final String UNAVAILABLE = "{\"error\": {\"code\": \"unavailable\", \"message\": \"\"}}";

    private final FakeServer server = new FakeServer();

    private OrbitHttp.Response get(OrbitHttp.Retry retry) {
        OrbitHttp http = server.http();
        return http.send(http.request("/v1/config").build(), retry);
    }

    @Test
    public void readsBodyAndHeaders() {
        server.answer(200, "{\"a\": 1}", "ETag", "\"c-1\"", "X-Request-Id", "01J");
        OrbitHttp.Response response = get(OrbitHttp.Retry.NONE);
        assertTrue(response.isSuccessful());
        assertEquals(1, response.body.get("a").getAsInt());
        assertEquals("\"c-1\"", response.etag);
        assertEquals("200 [01J]", response.toString());
        assertEquals("https://orbit.test/v1/config", server.requests.get(0).url().toString());
        assertEquals("Mauve/1.0.0 (10200; Android 34)", server.requests.get(0).header("User-Agent"));
    }

    @Test
    public void readsErrorCode() {
        server.answer(412, "{\"error\": {\"code\": \"revision_mismatch\", \"message\": \"\"}}");
        OrbitHttp.Response response = get(OrbitHttp.Retry.BACKGROUND);
        assertFalse(response.isSuccessful());
        assertEquals("revision_mismatch", response.code);
        assertEquals(1, server.requests.size());
    }

    @Test
    public void survivesHtmlFromAProxy() {
        server.answer(502, "<html>Bad gateway</html>");
        OrbitHttp.Response response = get(OrbitHttp.Retry.NONE);
        assertEquals(502, response.status);
        assertEquals(null, response.code);
    }

    @Test
    public void retriesTemporaryErrorsWithBackoff() {
        for (int i = 0; i < 4; i++) {
            server.answer(503, UNAVAILABLE);
        }
        server.answer(200, "{}");
        assertTrue(get(OrbitHttp.Retry.BACKGROUND).isSuccessful());
        assertEquals(4, server.sleeps.size());
        for (int i = 0; i < 4; i++) {
            long base = 1000L << i;
            assertTrue(server.sleeps.get(i) >= base * 0.8 && server.sleeps.get(i) <= base * 1.2);
        }
    }

    @Test
    public void givesUpAfterFiveAttempts() {
        for (int i = 0; i < 6; i++) {
            server.answer(500, "{}");
        }
        assertEquals(500, get(OrbitHttp.Retry.BACKGROUND).status);
        assertEquals(5, server.requests.size());
    }

    @Test
    public void doesNotRetryWhenSomebodyWaits() {
        server.answer(503, UNAVAILABLE);
        assertEquals(503, get(OrbitHttp.Retry.NONE).status);
        assertEquals(1, server.requests.size());
    }

    @Test
    public void doesNotRetryADisabledModule() {
        server.answer(503, "{\"error\": {\"code\": \"module_disabled\", \"message\": \"\"}}");
        assertEquals("module_disabled", get(OrbitHttp.Retry.BACKGROUND).code);
        assertEquals(1, server.requests.size());
    }

    @Test
    public void waitsForTheRateLimitOnce() {
        server.answer(429, "{}", "Retry-After", "120").answer(429, "{}", "Retry-After", "120");
        assertEquals(429, get(OrbitHttp.Retry.BACKGROUND).status);
        assertEquals(Arrays.asList(120_000L), server.sleeps);
    }

    @Test
    public void doesNotKeepTheUserWaitingForTheRateLimit() {
        server.answer(429, "{}", "Retry-After", "120");
        assertEquals(429, get(OrbitHttp.Retry.NONE).status);
        assertTrue(server.sleeps.isEmpty());
    }
}
