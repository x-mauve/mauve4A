package app.exteraless.orbit;

import android.os.Build;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.function.Predicate;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import okhttp3.Request;
import okio.ByteString;

/**
 * {@code /v1/backup}: the cloud copy of the settings of one account. Every call blocks.
 *
 * A copy this device hasn't seen is never overwritten unless the user chose to, and
 * keys written by a newer mauve survive an upload from this one.
 */
public final class OrbitBackup {

    private static final String PATH = "/v1/backup";
    private static final int ENVELOPE_VERSION = 1;
    private static final int SCHEMA_VERSION = 1;
    private static final String SCHEME_NONE = "none";
    private static final int MAX_CONFLICTS = 3;
    private static final int MAX_DEVICE_NAME = 64;
    /** Way above any real backup; keeps a broken one from eating the memory. */
    private static final int MAX_UNPACKED_BYTES = 16 * 1024 * 1024;

    public enum Status {
        OK,
        /** There is no cloud copy. */
        EMPTY,
        /** The cloud copy comes from another device and nobody decided to replace it yet. */
        FOREIGN,
        /** Made by a newer mauve in a format this one can't read; it must not be touched. */
        NEWER_FORMAT,
        TOO_LARGE,
        FAILED
    }

    public static final class Result {
        /** Nothing could be learned about the cloud copy. */
        public static final Result UNKNOWN = of(Status.FAILED);

        public final Status status;
        /** Opaque, but never 0 for an existing copy. */
        public final long revision;
        public final long updatedAt;
        /** Size of the stored data, 0 when unknown. */
        public final long dataBytes;
        /** The mauve that made the copy, null when unknown. */
        public final String versionName;
        /** Model of the device that made the copy, null when unknown. */
        public final String deviceName;
        /** This device wrote or restored exactly this copy. */
        public final boolean own;
        /** False when the copy couldn't be downloaded: it may still be an upload of this device whose answer was lost. */
        public final boolean ownerKnown;
        /** Set after a successful {@link #load}. */
        public final JsonObject settings;
        /** Short reason for logs and bug reports. */
        public final String error;

        private Result(Status status, long revision, long updatedAt, long dataBytes, String versionName,
                       String deviceName, boolean own, boolean ownerKnown, JsonObject settings, String error) {
            this.status = status;
            this.revision = revision;
            this.updatedAt = updatedAt;
            this.dataBytes = dataBytes;
            this.versionName = versionName;
            this.deviceName = deviceName;
            this.own = own;
            this.ownerKnown = ownerKnown;
            this.settings = settings;
            this.error = error;
        }

        private static Result of(Status status) {
            return new Result(status, 0, 0, 0, null, null, false, true, null, null);
        }

        private static Result failed(String error) {
            return new Result(Status.FAILED, 0, 0, 0, null, null, false, true, null, error);
        }

        private static Result failed(OrbitHttp.Response response) {
            return failed(response.toString());
        }
    }

    /** What this device knows about the copy it wrote or restored last. */
    public interface Memory {
        /** 0 for none. */
        long revision();

        /** Of the last upload attempt, null for none. */
        String sentHash();

        /** The cloud copy is the last upload attempt: it got through, only the answer was lost. */
        void onRecognized(Result copy);

        /** Called before every upload attempt, because its answer may get lost. */
        void onSending(String hash);
    }

    interface Transport {
        Request.Builder request(String path);

        OrbitHttp.Response send(Request.Builder request);
    }

    private final Transport transport;
    private final int versionCode;
    private final String versionName;
    private final String deviceName;
    private final long maxDataBytes;

    OrbitBackup(Transport transport, int versionCode, String versionName, String deviceName, long maxDataBytes) {
        this.transport = transport;
        this.versionCode = versionCode;
        this.versionName = versionName;
        this.deviceName = deviceName;
        this.maxDataBytes = maxDataBytes;
    }

    /** @param background true when nobody waits for the result on the screen */
    public static OrbitBackup forAccount(int account, long userId, boolean background) {
        OrbitHttp.Retry retry = background ? OrbitHttp.Retry.BACKGROUND : OrbitHttp.Retry.NONE;
        long maxDataBytes = Orbit.maxBackupBytes();
        return new OrbitBackup(new Transport() {
            @Override
            public Request.Builder request(String path) {
                return Orbit.http().request(path);
            }

            @Override
            public OrbitHttp.Response send(Request.Builder request) {
                return OrbitAccounts.send(account, userId, request, retry);
            }
        }, org.telegram.messenger.BuildConfig.VERSION_CODE, org.telegram.messenger.BuildConfig.MAUVE_VERSION_STRING,
                // Not the name the user gave the device: it often holds a real name
                Build.MODEL, maxDataBytes > 0 ? maxDataBytes : Long.MAX_VALUE);
    }

    /** Whether a copy exists and how old it is. */
    public Result meta() {
        OrbitHttp.Response response = transport.send(transport.request(PATH + "/meta").get());
        if (response.is(404)) {
            return Result.of(Status.EMPTY);
        }
        if (!response.isSuccessful() || response.body == null) {
            return Result.failed(response);
        }
        boolean readable = OrbitConfig.number(response.body, "envelope_version", ENVELOPE_VERSION) == ENVELOPE_VERSION
                && (!response.body.has("encryption_scheme")
                || SCHEME_NONE.equals(OrbitConfig.string(response.body, "encryption_scheme")));
        return described(readable ? Status.OK : Status.NEWER_FORMAT, response.body, null, false, null);
    }

    /** Like {@link #meta}, but also tells whose copy it is. One from elsewhere is downloaded in full to learn who made it. */
    public Result check(Memory memory) {
        Result meta = meta();
        if (meta.status != Status.OK) {
            return meta;
        }
        if (isRemembered(meta.revision, memory)) {
            return new Result(Status.OK, meta.revision, meta.updatedAt, meta.dataBytes, meta.versionName, null, true, true, null, null);
        }
        Copy copy = fetch();
        if (copy.failure != null) {
            if (copy.failure.status != Status.FAILED) {
                return copy.failure;
            }
            // Not knowing who made it doesn't make the copy go away
            return new Result(Status.OK, meta.revision, meta.updatedAt, meta.dataBytes, meta.versionName, null, false,
                    memory.sentHash() == null, null, null);
        }
        boolean own = isOwn(copy, memory);
        Result result = described(Status.OK, copy.response, copy.deviceName, own, null);
        if (own) {
            memory.onRecognized(result);
        }
        return result;
    }

    private static boolean isRemembered(long revision, Memory memory) {
        return revision != 0 && revision == memory.revision();
    }

    private static boolean isLastSent(Copy copy, Memory memory) {
        return copy.hash != null && copy.hash.equals(memory.sentHash());
    }

    private static boolean isOwn(Copy copy, Memory memory) {
        return isRemembered(copy.revision, memory) || isLastSent(copy, memory);
    }

    public Result load() {
        Copy copy = fetch();
        if (copy.failure != null) {
            return copy.failure;
        }
        if (copy.settings == null) {
            return Result.failed("broken backup");
        }
        return described(Status.OK, copy.response, copy.deviceName, false, copy.settings);
    }

    /**
     * Uploads the settings of this device.
     *
     * @param local   every setting this version knows and wants in the cloud
     * @param known   tells keys this version is responsible for from those of newer versions
     * @param replace the user agreed to replace a copy made by another device
     */
    public Result save(JsonObject local, Predicate<String> known, Memory memory, boolean replace) {
        OrbitHttp.Response response = null;
        for (int attempt = 0; attempt < MAX_CONFLICTS; attempt++) {
            Copy cloud = fetch();
            boolean create = cloud.failure != null && cloud.failure.status == Status.EMPTY;
            if (cloud.failure != null && !create) {
                return cloud.failure;
            }
            JsonObject merged = merge(create ? null : cloud.settings, local, known);
            // Compared as parsed text: a float written as 0.3 reads back as a different double
            boolean identical = !create && JsonParser.parseString(merged.toString()).equals(cloud.settings);
            if (identical && isLastSent(cloud, memory)) {
                return described(Status.OK, cloud.response, cloud.deviceName, true, null);
            }
            // An identical copy is written again without asking: the new revision tells the other device who saves now
            boolean mine = !create && cloud.settings != null && isOwn(cloud, memory);
            if (!create && !identical && !mine && !replace) {
                return described(Status.FOREIGN, cloud.response, cloud.deviceName, false, null);
            }
            if (!create && isLastSent(cloud, memory)) {
                // The next attempt replaces the hash this copy is known by
                memory.onRecognized(described(Status.OK, cloud.response, cloud.deviceName, true, null));
            }
            byte[] data;
            try {
                data = pack(merged, Math.max(SCHEMA_VERSION, cloud.schemaVersion), deviceName);
            } catch (IOException e) {
                return Result.failed(e.toString());
            }
            if (data.length > maxDataBytes) {
                return Result.of(Status.TOO_LARGE);
            }
            memory.onSending(hash(data));
            Request.Builder request = transport.request(PATH).put(OrbitHttp.body(envelope(data)));
            if (create) {
                request.header("If-None-Match", "*");
            } else {
                request.header("If-Match", "\"" + cloud.revision + "\"");
            }
            response = transport.send(request);
            if (response.isSuccessful() && response.body != null) {
                return described(Status.OK, response.body, usableName(deviceName), true, null);
            }
            if (response.is(413)) {
                return Result.of(Status.TOO_LARGE);
            }
            if (!response.is(412)) {
                break;
            }
            // Another device was faster: read its copy and decide again
        }
        return Result.failed(response);
    }

    public Result delete() {
        OrbitHttp.Response response = transport.send(transport.request(PATH).delete());
        return response.isSuccessful() ? Result.of(Status.EMPTY) : Result.failed(response);
    }

    private static final class Copy {
        Result failure;
        JsonObject response;
        long revision;
        int schemaVersion;
        String deviceName;
        /** Null when the data can't be decoded. */
        String hash;
        /** Null when the data can't be unpacked. */
        JsonObject settings;
    }

    private Copy fetch() {
        Copy copy = new Copy();
        OrbitHttp.Response response = transport.send(transport.request(PATH).get());
        if (response.is(404)) {
            copy.failure = Result.of(Status.EMPTY);
            return copy;
        }
        if (!response.isSuccessful() || response.body == null) {
            copy.failure = Result.failed(response);
            return copy;
        }
        copy.response = response.body;
        copy.revision = OrbitConfig.number(response.body, "revision", 0);
        JsonObject envelope = OrbitConfig.object(response.body, "envelope");
        if (OrbitConfig.number(envelope, "envelope_version", 0) != ENVELOPE_VERSION
                || !SCHEME_NONE.equals(OrbitConfig.string(OrbitConfig.object(envelope, "encryption"), "scheme"))) {
            copy.failure = described(Status.NEWER_FORMAT, response.body, null, false, null);
            return copy;
        }
        try {
            ByteString data = ByteString.decodeBase64(OrbitConfig.string(envelope, "data"));
            copy.hash = hash(data.toByteArray());
            JsonObject content = unpack(data.toByteArray());
            copy.schemaVersion = (int) OrbitConfig.number(content, "schema_version", 0);
            copy.deviceName = usableName(OrbitConfig.string(OrbitConfig.object(content, "device"), "name"));
            if (content.get("settings") instanceof JsonObject) {
                copy.settings = content.getAsJsonObject("settings");
            }
        } catch (IOException | RuntimeException e) {
            copy.settings = null;
        }
        return copy;
    }

    /** Copies made before the name was stored have none, and nobody promises that a stored one is sane. */
    private static String usableName(String name) {
        String trimmed = name != null ? name.trim() : "";
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > MAX_DEVICE_NAME ? trimmed.substring(0, MAX_DEVICE_NAME) : trimmed;
    }

    private static Result described(Status status, JsonObject meta, String deviceName, boolean own, JsonObject settings) {
        long updatedAt = 0;
        try {
            updatedAt = Instant.parse(OrbitConfig.string(meta, "updated_at")).toEpochMilli();
        } catch (RuntimeException ignore) {
            // Only shown in settings
        }
        return new Result(status, OrbitConfig.number(meta, "revision", 0), updatedAt,
                OrbitConfig.number(meta, "data_bytes", 0),
                OrbitConfig.string(OrbitConfig.object(meta, "written_by"), "version_name"), deviceName, own, true, settings, null);
    }

    private static String hash(byte[] data) {
        return ByteString.of(data).sha256().hex();
    }

    static JsonObject merge(JsonObject cloud, JsonObject local, Predicate<String> known) {
        JsonObject merged = new JsonObject();
        if (cloud != null) {
            for (Map.Entry<String, JsonElement> entry : cloud.entrySet()) {
                if (!known.test(entry.getKey())) {
                    merged.add(entry.getKey(), entry.getValue());
                }
            }
        }
        for (Map.Entry<String, JsonElement> entry : local.entrySet()) {
            merged.add(entry.getKey(), entry.getValue());
        }
        return merged;
    }

    private JsonObject envelope(byte[] data) {
        JsonObject writtenBy = new JsonObject();
        writtenBy.addProperty("version_code", versionCode);
        writtenBy.addProperty("version_name", versionName);
        JsonObject encryption = new JsonObject();
        encryption.addProperty("scheme", SCHEME_NONE);
        JsonObject envelope = new JsonObject();
        envelope.addProperty("envelope_version", ENVELOPE_VERSION);
        envelope.add("written_by", writtenBy);
        envelope.add("encryption", encryption);
        envelope.addProperty("data", ByteString.of(data).base64());
        return envelope;
    }

    static byte[] pack(JsonObject settings, int schemaVersion, String deviceName) throws IOException {
        JsonObject content = new JsonObject();
        content.addProperty("schema_version", schemaVersion);
        String name = usableName(deviceName);
        if (name != null) {
            JsonObject device = new JsonObject();
            device.addProperty("name", name);
            content.add("device", device);
        }
        content.add("settings", settings);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
            gzip.write(content.toString().getBytes(StandardCharsets.UTF_8));
        }
        return bytes.toByteArray();
    }

    static JsonObject unpack(byte[] data) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(data))) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = gzip.read(buffer)) != -1) {
                bytes.write(buffer, 0, read);
                if (bytes.size() > MAX_UNPACKED_BYTES) {
                    throw new IOException("backup is too large");
                }
            }
        }
        return JsonParser.parseString(new String(bytes.toByteArray(), StandardCharsets.UTF_8)).getAsJsonObject();
    }
}
