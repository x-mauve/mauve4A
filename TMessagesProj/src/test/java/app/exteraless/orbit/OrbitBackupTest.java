package app.exteraless.orbit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.function.Predicate;
import java.util.zip.GZIPOutputStream;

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
        }, 10200, "1.0.0", "Pixel 8", maxBytes);
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static String meta(long revision) {
        return "{\"revision\": " + revision + ", \"updated_at\": \"2026-12-21T09:41:05Z\"}";
    }

    private static String copy(long revision, int schema, String settings) throws IOException {
        return packed(revision, OrbitBackup.pack(json(settings), schema, null));
    }

    /** A copy with any JSON as its content, however broken. */
    private static String copyWith(long revision, String content) throws IOException {
        Buffer data = new Buffer();
        try (GZIPOutputStream gzip = new GZIPOutputStream(data.outputStream())) {
            gzip.write(content.getBytes(StandardCharsets.UTF_8));
        }
        return packed(revision, data.readByteArray());
    }

    private static String packed(long revision, byte[] data) {
        JsonObject body = json(meta(revision));
        body.add("envelope", json("{\"envelope_version\": 1, \"encryption\": {\"scheme\": \"none\"}, \"data\": \""
                + ByteString.of(data).base64() + "\"}"));
        return body.toString();
    }

    private static final class Remembered implements OrbitBackup.Memory {
        long revision;
        String sentHash;

        Remembered(long revision) {
            this.revision = revision;
        }

        @Override
        public long revision() {
            return revision;
        }

        @Override
        public String sentHash() {
            return sentHash;
        }

        @Override
        public void onRecognized(OrbitBackup.Result copy) {
            revision = copy.revision;
        }

        @Override
        public void onSending(String hash) {
            sentHash = hash;
        }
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
        OrbitBackup.Result result = backup(1000).save(json("{\"known.a\": true}"), KNOWN, new Remembered(0), false);
        assertEquals(OrbitBackup.Status.OK, result.status);
        assertEquals(1766311200000L, result.revision);
        Request put = server.requests.get(1);
        assertEquals("PUT", put.method());
        assertEquals("*", put.header("If-None-Match"));
        assertNull(put.header("If-Match"));
        assertEquals("{\"version_code\":10200,\"version_name\":\"1.0.0\"}", sent(1).get("written_by").toString());
        assertEquals("{\"scheme\":\"none\"}", sent(1).get("encryption").toString());
        assertEquals("{\"schema_version\":1,\"device\":{\"name\":\"Pixel 8\"},\"settings\":{\"known.a\":true}}", sentContent(1).toString());
    }

    @Test
    public void keepsKeysOfNewerVersions() throws IOException {
        server.answer(200, copy(7, 3, "{\"known.a\": 1, \"known.gone\": 1, \"future\": {\"x\": [1]}}")).answer(200, meta(8));
        assertEquals(8, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, new Remembered(7), false).revision);
        assertEquals("\"7\"", server.requests.get(1).header("If-Match"));
        assertEquals("{\"schema_version\":3,\"device\":{\"name\":\"Pixel 8\"},\"settings\":{\"future\":{\"x\":[1]},\"known.a\":2}}", sentContent(1).toString());
    }

    @Test
    public void doesNotUploadWhatIsAlreadyThere() throws IOException {
        String stored = copy(7, 1, "{\"known.a_float\": 0.3, \"known.b_long\": 5368324170671202286, \"known.c\": 1}");
        server.answer(200, stored);
        Remembered memory = new Remembered(7);
        memory.sentHash = ByteString.decodeBase64(json(stored).getAsJsonObject("envelope").get("data").getAsString()).sha256().hex();
        JsonObject local = new JsonObject();
        local.addProperty("known.c", 1);
        local.addProperty("known.a_float", 0.3f);
        local.addProperty("known.b_long", 5368324170671202286L);
        OrbitBackup.Result result = backup(1000).save(local, KNOWN, memory, false);
        assertEquals(OrbitBackup.Status.OK, result.status);
        assertEquals(7, result.revision);
        assertTrue(result.own);
        assertEquals(1, server.requests.size());
    }

    @Test
    public void asksBeforeReplacingACopyFromAnotherDevice() throws IOException {
        server.answer(200, copy(7, 1, "{\"known.a\": 1}"));
        assertEquals(OrbitBackup.Status.FOREIGN, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, new Remembered(0), false).status);
        assertEquals(1, server.requests.size());

        server.answer(200, copy(7, 1, "{\"known.a\": 1}")).answer(200, meta(8));
        assertEquals(OrbitBackup.Status.OK, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, new Remembered(0), true).status);
        assertEquals("\"7\"", server.requests.get(2).header("If-Match"));
    }

    @Test
    public void mergesAgainAfterLosingARace() throws IOException {
        server.answer(200, copy(7, 1, "{}")).answer(412, MISMATCH)
                .answer(200, copy(8, 1, "{\"future\": 1}")).answer(200, meta(9));
        assertEquals(9, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, new Remembered(7), true).revision);
        assertEquals("\"8\"", server.requests.get(3).header("If-Match"));
        assertTrue(sentContent(3).getAsJsonObject("settings").has("future"));
    }

    @Test
    public void givesUpAfterThreeLostRaces() throws IOException {
        for (int i = 0; i < 4; i++) {
            server.answer(200, copy(7 + i, 1, "{}")).answer(412, MISMATCH);
        }
        assertEquals(OrbitBackup.Status.FAILED, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, new Remembered(7), true).status);
        assertEquals(6, server.requests.size());
    }

    @Test
    public void neverTouchesAnUnknownScheme() {
        String encrypted = "{\"revision\": 7, \"envelope\": {\"envelope_version\": 1, \"encryption\": {\"scheme\": \"argon2id-xchacha20poly1305\"}, \"data\": \"AAAA\"}}";
        server.answer(200, encrypted).answer(200, encrypted);
        assertEquals(OrbitBackup.Status.NEWER_FORMAT, backup(1000).save(json("{}"), KNOWN, new Remembered(7), true).status);
        assertEquals(OrbitBackup.Status.NEWER_FORMAT, backup(1000).load().status);
        assertEquals(2, server.requests.size());
    }

    @Test
    public void replacesABrokenCopyOnlyWhenAsked() {
        String broken = "{\"revision\": 7, \"envelope\": {\"envelope_version\": 1, \"encryption\": {\"scheme\": \"none\"}, \"data\": \"AAAA\"}}";
        server.answer(200, broken).answer(200, broken).answer(200, broken).answer(200, meta(8));
        assertEquals(OrbitBackup.Status.FAILED, backup(1000).load().status);
        assertEquals(OrbitBackup.Status.FOREIGN, backup(1000).save(json("{}"), KNOWN, new Remembered(7), false).status);
        assertEquals(OrbitBackup.Status.OK, backup(1000).save(json("{}"), KNOWN, new Remembered(7), true).status);
    }

    @Test
    public void checksTheSizeBeforeUploading() {
        server.answer(404, NOT_FOUND);
        assertEquals(OrbitBackup.Status.TOO_LARGE, backup(10).save(json("{\"known.a\": 1}"), KNOWN, new Remembered(0), false).status);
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

    @Test
    public void writesTheDeviceName() throws IOException {
        server.answer(404, NOT_FOUND).answer(200, meta(8));
        backup(1000).save(json("{\"known.a\": true}"), KNOWN, new Remembered(0), false);
        assertEquals("{\"schema_version\":1,\"device\":{\"name\":\"Pixel 8\"},\"settings\":{\"known.a\":true}}", sentContent(1).toString());
    }

    @Test
    public void readsWhoMadeTheCopy() throws IOException {
        server.answer(200, copyWith(7, "{\"schema_version\": 1, \"device\": {\"name\": \" Galaxy Tab S9 \"}, \"settings\": {}}"));
        assertEquals("Galaxy Tab S9", backup(1000).load().deviceName);
    }

    @Test
    public void acceptsCopiesWithoutAUsableName() throws IOException {
        for (String device : new String[]{"", "\"device\": null,", "\"device\": \"Pixel 8\",", "\"device\": {},",
                "\"device\": {\"name\": 5},", "\"device\": {\"name\": \"  \"},"}) {
            server.answer(200, copyWith(7, "{\"schema_version\": 1, " + device + " \"settings\": {\"known.a\": 1}}"));
            OrbitBackup.Result result = backup(1000).load();
            assertEquals(device, OrbitBackup.Status.OK, result.status);
            assertNull(device, result.deviceName);
            assertTrue(device, result.settings.has("known.a"));
        }
    }

    @Test
    public void cutsAnOverlongName() throws IOException {
        server.answer(200, copyWith(7, "{\"schema_version\": 1, \"device\": {\"name\": \"" + "x".repeat(500) + "\"}, \"settings\": {}}"));
        assertEquals(64, backup(1000).load().deviceName.length());
    }

    @Test
    public void describesTheCopyFromItsMetadata() {
        server.answer(200, "{\"revision\": 7, \"updated_at\": \"2026-12-21T09:41:05Z\", \"data_bytes\": 18234, \"envelope_version\": 1,"
                + " \"encryption_scheme\": \"none\", \"written_by\": {\"version_code\": 10200, \"version_name\": \"1.0.0\"}}");
        OrbitBackup.Result result = backup(1000).meta();
        assertEquals(18234, result.dataBytes);
        assertEquals("1.0.0", result.versionName);
    }

    @Test
    public void recognizesANewerFormatFromTheMetadata() {
        server.answer(200, "{\"revision\": 7, \"envelope_version\": 2, \"encryption_scheme\": \"none\"}")
                .answer(200, "{\"revision\": 7, \"envelope_version\": 1, \"encryption_scheme\": \"argon2id-xchacha20poly1305\"}");
        assertEquals(OrbitBackup.Status.NEWER_FORMAT, backup(1000).meta().status);
        assertEquals(OrbitBackup.Status.NEWER_FORMAT, backup(1000).meta().status);
    }

    @Test
    public void asksWhenAnotherDeviceSavedInBetween() throws IOException {
        server.answer(200, copy(8, 1, "{\"known.a\": 1}"));
        assertEquals(OrbitBackup.Status.FOREIGN, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, new Remembered(7), false).status);
        assertEquals(1, server.requests.size());
    }

    @Test
    public void aLostRaceAsksInsteadOfOverwriting() throws IOException {
        server.answer(200, copy(7, 1, "{}")).answer(412, MISMATCH).answer(200, copy(8, 1, "{\"known.a\": 1}"));
        assertEquals(OrbitBackup.Status.FOREIGN, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, new Remembered(7), false).status);
        assertEquals(3, server.requests.size());
    }

    @Test
    public void recognizesItsOwnUploadAfterALostAnswer() throws IOException {
        Remembered memory = new Remembered(7);
        server.answer(200, copy(7, 1, "{}")).answer(500, "{}");
        assertEquals(OrbitBackup.Status.FAILED, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, memory, false).status);
        JsonObject stored = json(meta(8));
        stored.add("envelope", sent(1));
        server.answer(200, stored.toString()).answer(200, meta(9));
        assertEquals(9, backup(1000).save(json("{\"known.a\": 3}"), KNOWN, memory, false).revision);
        assertEquals("\"8\"", server.requests.get(3).header("If-Match"));
    }

    @Test
    public void takesOverAnIdenticalCopyWithoutAsking() throws IOException {
        server.answer(200, copy(8, 1, "{\"known.a\": 2}")).answer(200, meta(9));
        OrbitBackup.Result result = backup(1000).save(json("{\"known.a\": 2}"), KNOWN, new Remembered(0), false);
        assertEquals(OrbitBackup.Status.OK, result.status);
        assertEquals(9, result.revision);
        assertEquals("\"8\"", server.requests.get(1).header("If-Match"));
    }

    @Test
    public void writesARestoredCopyUnderItsOwnName() throws IOException {
        server.answer(200, copy(8, 1, "{\"known.a\": 2}")).answer(200, meta(9));
        assertEquals(9, backup(1000).save(json("{\"known.a\": 2}"), KNOWN, new Remembered(8), false).revision);
    }

    @Test
    public void checksItsOwnCopyWithoutDownloadingIt() {
        server.answer(200, meta(7));
        assertTrue(backup(1000).check(new Remembered(7)).own);
        assertEquals(1, server.requests.size());
    }

    @Test
    public void learnsWhoMadeAForeignCopy() throws IOException {
        server.answer(200, meta(8)).answer(200, copyWith(8, "{\"schema_version\": 1, \"device\": {\"name\": \"Galaxy Tab S9\"}, \"settings\": {}}"));
        OrbitBackup.Result result = backup(1000).check(new Remembered(7));
        assertFalse(result.own);
        assertEquals("Galaxy Tab S9", result.deviceName);
    }

    @Test
    public void aForeignCopyIsKnownEvenWhenItsDownloadFails() {
        server.answer(200, meta(8)).answer(500, "{}");
        OrbitBackup.Result result = backup(1000).check(new Remembered(7));
        assertEquals(OrbitBackup.Status.OK, result.status);
        assertFalse(result.own);
        assertTrue(result.ownerKnown);
        assertNull(result.deviceName);
    }

    @Test
    public void aCopyThatMayBeALostUploadHasNoKnownOwner() {
        Remembered memory = new Remembered(7);
        memory.onSending("hash");
        server.answer(200, meta(8)).answer(500, "{}");
        OrbitBackup.Result result = backup(1000).check(memory);
        assertEquals(OrbitBackup.Status.OK, result.status);
        assertFalse(result.own);
        assertFalse(result.ownerKnown);
    }

    @Test
    public void staysOwnWhenTwoAnswersInARowAreLost() throws IOException {
        Remembered memory = new Remembered(7);
        server.answer(200, copy(7, 1, "{}")).answer(500, "{}");
        backup(1000).save(json("{\"known.a\": 2}"), KNOWN, memory, false);
        JsonObject stored = json(meta(8));
        stored.add("envelope", sent(1));
        // The first upload got through, the second one didn't
        server.answer(200, stored.toString()).answer(500, "{}");
        backup(1000).save(json("{\"known.a\": 3}"), KNOWN, memory, false);
        server.answer(200, stored.toString()).answer(200, meta(9));
        assertEquals(OrbitBackup.Status.OK, backup(1000).save(json("{\"known.a\": 3}"), KNOWN, memory, false).status);
    }

    @Test
    public void checkRecognizesALostUpload() throws IOException {
        Remembered memory = new Remembered(7);
        server.answer(200, copy(7, 1, "{}")).answer(500, "{}");
        backup(1000).save(json("{\"known.a\": 2}"), KNOWN, memory, false);
        JsonObject stored = json(meta(8));
        stored.add("envelope", sent(1));
        server.answer(200, meta(8)).answer(200, stored.toString());
        assertTrue(backup(1000).check(memory).own);
        assertEquals(8, memory.revision);
    }

    @Test
    public void tellsWhoMadeTheCopyInTheWay() throws IOException {
        server.answer(200, copyWith(8, "{\"schema_version\": 1, \"device\": {\"name\": \"Galaxy Tab S9\"}, \"settings\": {\"known.a\": 1}}"));
        OrbitBackup.Result result = backup(1000).save(json("{\"known.a\": 2}"), KNOWN, new Remembered(7), false);
        assertEquals("Galaxy Tab S9", result.deviceName);
        assertEquals(1797846065000L, result.updatedAt);
    }
}
