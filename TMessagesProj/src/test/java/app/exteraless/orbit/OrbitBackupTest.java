package app.exteraless.orbit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

import java.io.IOException;
import java.util.function.Predicate;

import okhttp3.Request;
import okio.Buffer;
import okio.ByteString;

public class OrbitBackupTest {

    private static final Predicate<String> KNOWN = key -> key.startsWith("known");
    private static final String NOT_FOUND = "{\"error\": {\"code\": \"not_found\", \"message\": \"\"}}";
    private static final String MISMATCH = "{\"error\": {\"code\": \"revision_mismatch\", \"message\": \"\"}}";

    private final FakeServer server = new FakeServer();

    private OrbitBackup backup(long maxBytes) {
        OrbitHttp http = server.http();
        return new OrbitBackup(new OrbitBackup.Transport() {
            @Override
            public Request.Builder request(String path) {
                return http.request(path);
            }

            @Override
            public OrbitHttp.Response send(Request.Builder request) {
                return http.send(request.build(), OrbitHttp.Retry.NONE);
            }
        }, 10200, "1.0.0", maxBytes);
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static String meta(long revision) {
        return "{\"revision\": " + revision + ", \"updated_at\": \"2026-12-21T09:41:05Z\"}";
    }

    private static String copy(long revision, int schema, String settings) throws IOException {
        JsonObject body = json(meta(revision));
        body.add("envelope", json("{\"envelope_version\": 1, \"encryption\": {\"scheme\": \"none\"}, \"data\": \""
                + ByteString.of(OrbitBackup.pack(json(settings), schema)).base64() + "\"}"));
        return body.toString();
    }

    private JsonObject sent(int index) throws IOException {
        Buffer buffer = new Buffer();
        server.requests.get(index).body().writeTo(buffer);
        return json(buffer.readUtf8());
    }

    private JsonObject sentContent(int index) throws IOException {
        return OrbitBackup.unpack(ByteString.decodeBase64(sent(index).get("data").getAsString()).toByteArray());
    }

    @Test
    public void createsTheFirstCopy() throws IOException {
        server.answer(404, NOT_FOUND).answer(200, meta(1766311200000L));
        OrbitBackup.Result result = backup(1000).save(json("{\"known.a\": true}"), KNOWN, 0, false);
        assertEquals(OrbitBackup.Status.OK, result.status);
        assertEquals(1766311200000L, result.revision);
        Request put = server.requests.get(1);
        assertEquals("PUT", put.method());
        assertEquals("*", put.header("If-None-Match"));
        assertNull(put.header("If-Match"));
        assertEquals("{\"version_code\":10200,\"version_name\":\"1.0.0\"}", sent(1).get("written_by").toString());
        assertEquals("{\"scheme\":\"none\"}", sent(1).get("encryption").toString());
        assertEquals("{\"schema_version\":1,\"settings\":{\"known.a\":true}}", sentContent(1).toString());
    }

    @Test
    public void keepsKeysOfNewerVersions() throws IOException {
        server.answer(200, copy(7, 3, "{\"known.a\": 1, \"known.gone\": 1, \"future\": {\"x\": [1]}}")).answer(200, meta(8));
        assertEquals(8, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, 7, false).revision);
        assertEquals("\"7\"", server.requests.get(1).header("If-Match"));
        assertEquals("{\"schema_version\":3,\"settings\":{\"future\":{\"x\":[1]},\"known.a\":2}}", sentContent(1).toString());
    }

    @Test
    public void doesNotUploadWhatIsAlreadyThere() throws IOException {
        server.answer(200, copy(7, 1, "{\"known.a_float\": 0.3, \"known.b_long\": 5368324170671202286, \"known.c\": 1}"));
        JsonObject local = new JsonObject();
        local.addProperty("known.c", 1);
        local.addProperty("known.a_float", 0.3f);
        local.addProperty("known.b_long", 5368324170671202286L);
        OrbitBackup.Result result = backup(1000).save(local, KNOWN, 7, false);
        assertEquals(OrbitBackup.Status.OK, result.status);
        assertEquals(7, result.revision);
        assertEquals(1, server.requests.size());
    }

    @Test
    public void asksBeforeReplacingACopyFromAnotherDevice() throws IOException {
        server.answer(200, copy(7, 1, "{\"known.a\": 1}"));
        assertEquals(OrbitBackup.Status.FOREIGN, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, 0, false).status);
        assertEquals(1, server.requests.size());

        server.answer(200, copy(7, 1, "{\"known.a\": 1}")).answer(200, meta(8));
        assertEquals(OrbitBackup.Status.OK, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, 0, true).status);
        assertEquals("\"7\"", server.requests.get(2).header("If-Match"));
    }

    @Test
    public void mergesAgainAfterLosingARace() throws IOException {
        server.answer(200, copy(7, 1, "{}")).answer(412, MISMATCH)
                .answer(200, copy(8, 1, "{\"future\": 1}")).answer(200, meta(9));
        assertEquals(9, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, 7, false).revision);
        assertEquals("\"8\"", server.requests.get(3).header("If-Match"));
        assertTrue(sentContent(3).getAsJsonObject("settings").has("future"));
    }

    @Test
    public void givesUpAfterThreeLostRaces() throws IOException {
        for (int i = 0; i < 4; i++) {
            server.answer(200, copy(7 + i, 1, "{}")).answer(412, MISMATCH);
        }
        assertEquals(OrbitBackup.Status.FAILED, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, 7, false).status);
        assertEquals(6, server.requests.size());
    }

    @Test
    public void neverTouchesAnUnknownScheme() {
        String encrypted = "{\"revision\": 7, \"envelope\": {\"envelope_version\": 1, \"encryption\": {\"scheme\": \"argon2id-xchacha20poly1305\"}, \"data\": \"AAAA\"}}";
        server.answer(200, encrypted).answer(200, encrypted);
        assertEquals(OrbitBackup.Status.NEWER_FORMAT, backup(1000).save(json("{}"), KNOWN, 7, true).status);
        assertEquals(OrbitBackup.Status.NEWER_FORMAT, backup(1000).load().status);
        assertEquals(2, server.requests.size());
    }

    @Test
    public void replacesABrokenCopyOnlyWhenAsked() {
        String broken = "{\"revision\": 7, \"envelope\": {\"envelope_version\": 1, \"encryption\": {\"scheme\": \"none\"}, \"data\": \"AAAA\"}}";
        server.answer(200, broken).answer(200, broken).answer(200, broken).answer(200, meta(8));
        assertEquals(OrbitBackup.Status.FAILED, backup(1000).load().status);
        assertEquals(OrbitBackup.Status.FOREIGN, backup(1000).save(json("{}"), KNOWN, 7, false).status);
        assertEquals(OrbitBackup.Status.OK, backup(1000).save(json("{}"), KNOWN, 7, true).status);
    }

    @Test
    public void checksTheSizeBeforeUploading() {
        server.answer(404, NOT_FOUND);
        assertEquals(OrbitBackup.Status.TOO_LARGE, backup(10).save(json("{\"known.a\": 1}"), KNOWN, 0, false).status);
        assertEquals(1, server.requests.size());
    }

    @Test
    public void loadsSettings() throws IOException {
        server.answer(200, copy(1766311200001L, 1, "{\"known.id_long\": 5368324170671202286}"));
        OrbitBackup.Result result = backup(1000).load();
        assertEquals(OrbitBackup.Status.OK, result.status);
        assertEquals(1766311200001L, result.revision);
        assertEquals(1797846065000L, result.updatedAt);
        assertEquals(5368324170671202286L, result.settings.get("known.id_long").getAsLong());
        assertFalse(result.settings.has("schema_version"));
    }
}
