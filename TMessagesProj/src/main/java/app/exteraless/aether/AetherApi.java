package app.exteraless.aether;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import org.telegram.messenger.FileLog;

import java.util.List;
import java.util.function.Function;

/**
 * One method per route of Aether Native v1, and no generic call on purpose.
 * Blocks: never call it from the UI thread.
 */
public final class AetherApi {

    public static final class Result<T> {
        /** Null on failure. */
        public final T value;
        /** Null on success. */
        public final AetherError error;

        private Result(T value, AetherError error) {
            this.value = value;
            this.error = error;
        }

        static <T> Result<T> success(T value) {
            return new Result<>(value, null);
        }

        static <T> Result<T> failure(AetherError error) {
            return new Result<>(null, error);
        }

        public boolean isSuccessful() {
            return error == null;
        }
    }

    /** What the bot has to be told to connect this phone to the account. */
    static final class Registration {
        final String deviceId;
        final String code;
        final int codeExpiresIn;
        final String bot;
        final String startParam;

        private Registration(JsonObject json) {
            deviceId = AetherJson.string(AetherJson.required(json, "device_id"));
            code = AetherJson.string(AetherJson.required(json, "code"));
            codeExpiresIn = AetherJson.integer(json, "code_expires_in");
            bot = AetherJson.string(AetherJson.required(json, "bot"));
            startParam = AetherJson.string(AetherJson.required(json, "start_param"));
        }
    }

    static final class Self {
        final String deviceId;
        /** May be one this version doesn't know. */
        final String state;
        /** Where the person can fix the state; null when there is nothing to open. */
        final String link;

        private Self(JsonObject json) {
            deviceId = AetherJson.string(AetherJson.required(json, "device_id"));
            state = AetherJson.string(AetherJson.required(json, "state"));
            link = AetherJson.string(json, "link");
        }
    }

    static final class Feed {
        final List<AetherMessage> deleted;
        /** Goes into the next request. */
        final String cursor;
        final boolean hasMore;
        /** Where a feed without a cursor started; 0 when absent. */
        final long since;

        private Feed(JsonObject json) {
            deleted = AetherJson.list(json, "events", event -> deletedIn(event.getAsJsonObject()));
            cursor = AetherJson.string(AetherJson.required(json, "cursor"));
            hasMore = AetherJson.flag(json, "has_more");
            since = AetherJson.number(json, "since");
        }

        private static AetherMessage deletedIn(JsonObject event) {
            // The server may learn to send other events
            JsonObject message = "deleted".equals(AetherJson.string(event, "type")) ? AetherJson.object(event, "message") : null;
            return message != null ? AetherMessage.parse(message) : null;
        }
    }

    static final class Window {
        final List<AetherMessage> messages;
        /** The answer is complete up to this number. */
        final int coveredMaxId;
        final boolean truncated;

        private Window(JsonObject json) {
            messages = AetherJson.list(json, "messages", message -> AetherMessage.parse(message.getAsJsonObject()));
            // Reading a missing one as 0 would mark nothing as covered and ask forever
            AetherJson.required(json, "covered_max_id");
            coveredMaxId = AetherJson.integer(json, "covered_max_id");
            truncated = AetherJson.flag(json, "truncated");
        }
    }

    public static final class History {
        /** Newest first. */
        public final List<AetherMessage.Version> versions;
        /** How many versions the plan shows. */
        public final int depth;
        public final boolean truncated;

        private History(JsonObject json) {
            versions = AetherJson.list(json, "versions", version -> AetherMessage.parseVersion(version.getAsJsonObject()));
            depth = AetherJson.integer(json, "depth");
            truncated = AetherJson.flag(json, "truncated");
        }

        /** Whether there is anything besides what the message says now. */
        public boolean hasEarlier() {
            return versions.stream().anyMatch(version -> !version.current);
        }
    }

    private final AetherHttp http;

    AetherApi(AetherHttp http) {
        this.http = http;
    }

    /** Unix seconds by the server's clock, as far as it is known. */
    long now() {
        return http.now();
    }

    /** @param signer the new key with an empty device ID */
    Result<Registration> register(AetherHttp.Signer signer, String publicKey, String name, String clientVersion,
                                  String sessionRef, String language) {
        JsonObject body = new JsonObject();
        body.addProperty("public_key", publicKey);
        body.addProperty("name", name);
        body.addProperty("client_version", clientVersion);
        body.addProperty("session_ref", sessionRef);
        body.addProperty("language", language);
        return result("register", http.send("POST", "/devices", body, signer), Registration::new);
    }

    Result<Self> self(AetherHttp.Signer signer) {
        return result("self", http.send("GET", "/devices/self", null, signer), Self::new);
    }

    Result<AetherDevices> devices(AetherHttp.Signer signer) {
        return result("devices", http.send("GET", "/devices", null, signer), AetherDevices::parse);
    }

    /** A device that is already gone counts as revoked. */
    Result<Boolean> revoke(AetherHttp.Signer signer, String deviceId) {
        Result<Boolean> result = result("revoke", http.send("DELETE", "/devices/" + deviceId, null, signer),
                data -> AetherJson.flag(AetherJson.required(data, "revoked")));
        // A repeat after a lost answer finds nothing, because the first request did the work
        return !result.isSuccessful() && result.error.kind == AetherError.Kind.NOT_FOUND ? Result.success(true) : result;
    }

    /** @param cursor null for the first page */
    Result<Feed> sync(AetherHttp.Signer signer, String cursor) {
        JsonObject body = new JsonObject();
        if (cursor != null) {
            body.addProperty("cursor", cursor);
        }
        return result("sync", http.send("POST", "/sync", body, signer), Feed::new);
    }

    Result<Window> deleted(AetherHttp.Signer signer, long peer, int minId, int maxId) {
        JsonObject body = new JsonObject();
        body.addProperty("peer", peer);
        body.addProperty("min_id", minId);
        body.addProperty("max_id", maxId);
        return result("deleted", http.send("POST", "/chats/deleted", body, signer), Window::new);
    }

    Result<History> history(AetherHttp.Signer signer, long peer, int messageId) {
        JsonObject body = new JsonObject();
        body.addProperty("peer", peer);
        body.addProperty("message_id", messageId);
        return result("history", http.send("POST", "/chats/history", body, signer), History::new);
    }

    Result<AetherOverview> overview(AetherHttp.Signer signer) {
        return result("overview", http.send("GET", "/overview", null, signer), AetherOverview::parse);
    }

    Result<AetherSettings> settings(AetherHttp.Signer signer) {
        return result("settings", http.send("GET", "/settings", null, signer), AetherSettings::parse);
    }

    /**
     * The server takes one field per request.
     *
     * @param value a String, a Boolean or a Number
     */
    Result<AetherSettings> change(AetherHttp.Signer signer, String field, Object value) {
        JsonObject body = new JsonObject();
        body.add(field, value instanceof Boolean ? new JsonPrimitive((Boolean) value)
                : value instanceof Number ? new JsonPrimitive((Number) value) : new JsonPrimitive((String) value));
        return result("change", http.send("PATCH", "/settings", body, signer), AetherSettings::parse);
    }

    // Only the route and the code are logged: the rest is about the person
    private static <T> Result<T> result(String route, AetherHttp.Answer answer, Function<JsonObject, T> parse) {
        if (!answer.isSuccessful()) {
            FileLog.e("aether: " + route + " failed: " + answer.code);
            return Result.failure(AetherError.of(answer));
        }
        try {
            T value = parse.apply(answer.data);
            FileLog.d("aether: " + route + " answered");
            return Result.success(value);
        } catch (RuntimeException e) {
            FileLog.e("aether: " + route + " answered against the contract");
            return Result.failure(AetherError.broken());
        }
    }
}
