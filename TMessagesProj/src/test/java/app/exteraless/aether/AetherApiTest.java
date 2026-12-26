package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public class AetherApiTest {

    // The example of the contract, but with every kind of field filled in
    private static final String MESSAGE = "{\"peer\": 1234567890123, \"message_id\": 4521, \"from\": 1234567, \"out\": true,"
            + "\"date\": 1731600000, \"edit_date\": 1731600100, \"deleted_at\": 1731603600,"
            + "\"text\": \"some text\", \"entities\": [{\"type\": \"bold\", \"offset\": 0, \"length\": 4},"
            + "{\"type\": \"text_link\", \"offset\": 5, \"length\": 4, \"url\": \"https://example.com\"},"
            + "{\"type\": \"pre\", \"offset\": 5, \"length\": 1, \"language\": \"java\"},"
            + "{\"type\": \"text_mention\", \"offset\": 5, \"length\": 2, \"user_id\": 6000000001},"
            + "{\"type\": \"custom_emoji\", \"offset\": 5, \"length\": 3, \"custom_emoji_id\": \"5368324170671202286\"}],"
            + "\"reply_to_message_id\": 4500,"
            + "\"forward\": {\"from_id\": 77, \"from_name\": \"Ann\", \"date\": 1731500000},"
            + "\"media\": {\"type\": \"photo\"}, \"grouped_id\": \"g1\", \"has_history\": true}";
    private static final String BARE_MESSAGE = "{\"peer\": 1234567, \"message_id\": 4522, \"from\": 1234567, \"out\": false,"
            + "\"date\": 1731600000, \"edit_date\": 0, \"deleted_at\": 1731603600, \"text\": \"\", \"entities\": [],"
            + "\"reply_to_message_id\": 0, \"forward\": null, \"media\": null, \"grouped_id\": \"\", \"has_history\": false}";
    private static final String SETTINGS = "{\"language\": {\"value\": \"ru\", \"options\": [\"en\", \"ru\"]},"
            + "\"retention_mode\": {\"value\": \"keep\", \"options\": [\"keep\", \"rotate\", \"smart\"]},"
            + "\"retention_ttl_seconds\": {\"value\": 0, \"options\": [0, 2592000]},"
            + "\"retention_in_chat\": {\"value\": true},"
            + "\"actions_prefix\": {\"value\": \".\", \"options\": [\".\", \"/\"]},"
            + "\"vault_reveal_ttl_seconds\": {\"value\": 60, \"locked\": {\"tier\": \"plus\"}}}";

    private final FakeAether server = new FakeAether();
    private final AetherApi api = new AetherApi(server.http(() -> 1764633600L));
    private final AetherHttp.Signer signer = new AetherHttp.Signer("d1", FakeAether.privateKey());

    private void answer(String data) {
        server.answer(200, "{\"ok\":true,\"data\":" + data + "}");
    }

    private void refuse(int status, String code, String extra) {
        server.answer(status, "{\"ok\":false,\"error\":{\"code\":\"" + code + "\",\"message\":\"\"" + extra + "}}");
    }

    private void assertSent(String method, String path, String body) {
        int last = server.requests.size() - 1;
        assertEquals(method, server.requests.get(last).method());
        assertEquals("/native/v1" + path, FakeAether.pathOf(server.requests.get(last)));
        assertEquals(body, server.body(last));
    }

    @Test
    public void registersWithTheContractsFields() {
        answer("{\"device_id\":\"d9\",\"code\":\"abc\",\"code_expires_in\":120,\"bot\":\"aetherBot\",\"start_param\":\"n_abc\"}");
        AetherApi.Registration registration = api.register(new AetherHttp.Signer("", FakeAether.privateKey()),
                "KEY", "Pixel 8", "1.4.0", "0123456789abcdef", "ru").value;
        assertSent("POST", "/devices", server.body(0));
        JsonObject body = JsonParser.parseString(server.body(0)).getAsJsonObject();
        assertEquals(Set.of("public_key", "name", "client_version", "session_ref", "language"), body.keySet());
        assertEquals("KEY", body.get("public_key").getAsString());
        assertEquals("Pixel 8", body.get("name").getAsString());
        assertEquals("1.4.0", body.get("client_version").getAsString());
        assertEquals("0123456789abcdef", body.get("session_ref").getAsString());
        assertEquals("ru", body.get("language").getAsString());
        assertEquals("d9", registration.deviceId);
        assertEquals("abc", registration.code);
        assertEquals(120, registration.codeExpiresIn);
        assertEquals("aetherBot", registration.bot);
        assertEquals("n_abc", registration.startParam);
    }

    @Test
    public void readsTheStateOfThisDevice() {
        answer("{\"device_id\":\"d1\",\"state\":\"active\"}");
        answer("{\"device_id\":\"d1\",\"state\":\"something_new\",\"link\":\"https://t.me/aetherBot\",\"extra\":[1]}");
        AetherApi.Self self = api.self(signer).value;
        assertSent("GET", "/devices/self", "");
        assertEquals("d1", self.deviceId);
        assertEquals("active", self.state);
        assertNull(self.link);
        self = api.self(signer).value;
        assertEquals("something_new", self.state);
        assertEquals("https://t.me/aetherBot", self.link);
    }

    @Test
    public void readsTheDevices() {
        answer("{\"devices\":[{\"device_id\":\"d1\",\"name\":\"Pixel 8\",\"client_version\":\"1.4.0\",\"session_ref\":\"ab\","
                + "\"created_at\":1764000000,\"seen_at\":1764633600,\"current\":true}],\"limit\":5}");
        AetherDevices answer = api.devices(signer).value;
        assertSent("GET", "/devices", "");
        assertEquals(5, answer.limit);
        List<AetherDevice> devices = answer.list;
        assertEquals(1, devices.size());
        AetherDevice device = devices.get(0);
        assertEquals("d1", device.id);
        assertEquals("Pixel 8", device.name);
        assertEquals("1.4.0", device.clientVersion);
        assertEquals("ab", device.sessionRef);
        assertEquals(1764000000L, device.createdAt);
        assertEquals(1764633600L, device.seenAt);
        assertTrue(device.current);
    }

    @Test
    public void revokesADevice() {
        answer("{\"revoked\":true}");
        assertTrue(api.revoke(signer, "d2").value);
        assertSent("DELETE", "/devices/d2", "");
    }

    /** What a repeated request gets when the first one arrived and its answer was lost. */
    @Test
    public void aDeviceThatIsGoneIsRevoked() {
        server.fail(new IOException());
        refuse(404, "not_found", "");
        AetherApi.Result<Boolean> result = api.revoke(signer, "d2");
        assertTrue(result.isSuccessful());
        assertTrue(result.value);
        refuse(429, "rate_limited", "");
        assertFalse(api.revoke(signer, "d2").isSuccessful());
    }

    @Test
    public void asksTheFirstPageWithoutACursor() {
        answer("{\"events\":[],\"cursor\":\"c1\",\"has_more\":false,\"since\":1764000000}");
        AetherApi.Feed feed = api.sync(signer, null).value;
        assertSent("POST", "/sync", "{}");
        assertEquals("c1", feed.cursor);
        assertFalse(feed.hasMore);
        assertEquals(1764000000L, feed.since);
        assertTrue(feed.deleted.isEmpty());
    }

    @Test
    public void asksTheNextPageWithItsCursor() {
        answer("{\"events\":[],\"cursor\":\"c2\",\"has_more\":true}");
        AetherApi.Feed feed = api.sync(signer, "c1").value;
        assertSent("POST", "/sync", "{\"cursor\":\"c1\"}");
        assertTrue(feed.hasMore);
        assertEquals(0, feed.since);
    }

    @Test
    public void readsAMessageWithEverything() {
        answer("{\"events\":[{\"type\":\"deleted\",\"message\":" + MESSAGE + "}],\"cursor\":\"c\",\"has_more\":false}");
        AetherMessage message = api.sync(signer, null).value.deleted.get(0);
        assertEquals(1234567890123L, message.peer);
        assertEquals(4521, message.messageId);
        assertEquals(1234567L, message.from);
        assertTrue(message.out);
        assertEquals(1731600000L, message.date);
        assertEquals(1731600100L, message.editDate);
        assertEquals(1731603600L, message.deletedAt);
        assertEquals("some text", message.text);
        assertEquals(4500, message.replyToMessageId);
        assertEquals("photo", message.mediaType);
        assertEquals("g1", message.groupedId);
        assertTrue(message.hasHistory);
        assertEquals(77, message.forward.fromId);
        assertEquals("Ann", message.forward.fromName);
        assertEquals(1731500000L, message.forward.date);
        assertEquals(5, message.entities.size());
        assertEquals("bold", message.entities.get(0).type);
        assertEquals(0, message.entities.get(0).offset);
        assertEquals(4, message.entities.get(0).length);
        assertEquals("https://example.com", message.entities.get(1).url);
        assertEquals("java", message.entities.get(2).language);
        assertEquals(6000000001L, message.entities.get(3).userId);
        assertEquals("5368324170671202286", message.entities.get(4).customEmojiId);
    }

    @Test
    public void readsAMessageWithNothing() {
        answer("{\"events\":[{\"type\":\"deleted\",\"message\":" + BARE_MESSAGE + "}],\"cursor\":\"c\",\"has_more\":false}");
        AetherMessage message = api.sync(signer, null).value.deleted.get(0);
        assertEquals("", message.text);
        assertFalse(message.out);
        assertNull(message.forward);
        assertNull(message.mediaType);
        assertTrue(message.entities.isEmpty());
        assertEquals(0, message.replyToMessageId);
        assertFalse(message.hasHistory);
    }

    @Test
    public void skipsEventsItDoesNotKnow() {
        answer("{\"events\":[{\"type\":\"restored\",\"message\":" + MESSAGE + "},"
                + "{\"type\":\"deleted\",\"message\":{\"message_id\":1,\"text\":\"\"}},"
                + "{\"type\":\"wiped\"},"
                + "{\"type\":\"deleted\",\"message\":" + BARE_MESSAGE + "}],\"cursor\":\"c\",\"has_more\":false}");
        List<AetherMessage> deleted = api.sync(signer, null).value.deleted;
        assertEquals(1, deleted.size());
        assertEquals(4522, deleted.get(0).messageId);
    }

    @Test
    public void readsAWindowThatWasCut() {
        answer("{\"messages\":[" + MESSAGE + "," + BARE_MESSAGE + "],\"covered_max_id\":4522,\"truncated\":true}");
        AetherApi.Window window = api.deleted(signer, 1234567890123L, 4000, 5000).value;
        assertSent("POST", "/chats/deleted", "{\"peer\":1234567890123,\"min_id\":4000,\"max_id\":5000}");
        assertEquals(2, window.messages.size());
        assertEquals(4522, window.coveredMaxId);
        assertTrue(window.truncated);
    }

    @Test
    public void readsAHistory() {
        answer("{\"versions\":[{\"text\":\"new\",\"entities\":[{\"type\":\"bold\",\"offset\":0,\"length\":3}],\"media\":{\"type\":\"video\"},"
                + "\"edited_at\":1731600100,\"current\":true},"
                + "{\"text\":\"old\",\"entities\":[],\"media\":null,\"edited_at\":0,\"current\":false}],\"depth\":10,\"truncated\":true}");
        AetherApi.History history = api.history(signer, 5, 6).value;
        assertSent("POST", "/chats/history", "{\"peer\":5,\"message_id\":6}");
        assertEquals(10, history.depth);
        assertTrue(history.truncated);
        AetherMessage.Version current = history.versions.get(0);
        assertEquals("new", current.text);
        assertEquals("bold", current.entities.get(0).type);
        assertEquals("video", current.mediaType);
        assertEquals(1731600100L, current.editedAt);
        assertTrue(current.current);
        assertNull(history.versions.get(1).mediaType);
        assertFalse(history.versions.get(1).current);
    }

    @Test
    public void readsTheOverview() {
        answer("{\"plan\":{\"tier\":\"plus\",\"name\":\"Plus\",\"until\":1770000000,\"trial\":true,\"gift\":false,\"auto_renew\":true},"
                + "\"balance_cents\":1250,\"member_since\":1700000000,"
                + "\"archive\":{\"messages\":6000000000,\"chats\":12,\"vault_entries\":3},"
                + "\"limits\":[{\"key\":\"archive:messages\",\"limit\":-1,\"used\":0},{\"key\":\"history:versions\",\"limit\":50}],"
                + "\"referral\":{\"invited\":4,\"earned_cents\":300,\"percent\":20},"
                + "\"links\":{\"store\":\"https://t.me/a?start=s\",\"topup\":\"https://t.me/a?start=t\",\"invite\":\"https://t.me/a?start=i\"}}");
        AetherOverview overview = api.overview(signer).value;
        assertSent("GET", "/overview", "");
        assertEquals("plus", overview.plan.tier);
        assertEquals("Plus", overview.plan.name);
        assertEquals(1770000000L, overview.plan.until);
        assertTrue(overview.plan.trial);
        assertFalse(overview.plan.gift);
        assertTrue(overview.plan.autoRenew);
        assertEquals(1250, overview.balanceCents);
        assertEquals(1700000000L, overview.memberSince);
        assertEquals(6000000000L, overview.archive.messages);
        assertEquals(12, overview.archive.chats);
        assertEquals(3, overview.archive.vaultEntries);
        assertEquals("archive:messages", overview.limits.get(0).key);
        assertEquals(-1, overview.limits.get(0).limit);
        assertEquals(Long.valueOf(0), overview.limits.get(0).used);
        assertEquals(50, overview.limits.get(1).limit);
        assertNull(overview.limits.get(1).used);
        assertEquals(4, overview.referral.invited);
        assertEquals(300, overview.referral.earnedCents);
        assertEquals(20, overview.referral.percent);
        assertEquals("https://t.me/a?start=s", overview.links.store);
        assertEquals("https://t.me/a?start=t", overview.links.topup);
        assertEquals("https://t.me/a?start=i", overview.links.invite);
    }

    @Test
    public void readsSettingsWithLocksAndUnknownOptions() {
        answer(SETTINGS);
        AetherSettings settings = api.settings(signer).value;
        assertSent("GET", "/settings", "");
        assertEquals("ru", settings.language.value);
        assertEquals("keep", settings.retentionMode.value);
        assertEquals(List.of("keep", "rotate", "smart"), settings.retentionMode.options);
        assertNull(settings.retentionMode.lockedTier);
        assertEquals(List.of(0L, 2592000L), settings.retentionTtlSeconds.options);
        assertEquals(true, settings.retentionInChat.value);
        assertTrue(settings.retentionInChat.options.isEmpty());
        assertEquals(".", settings.actionsPrefix.value);
        assertEquals(Long.valueOf(60), settings.vaultRevealTtlSeconds.value);
        assertEquals("plus", settings.vaultRevealTtlSeconds.lockedTier);
    }

    @Test
    public void changesOneSetting() {
        answer(SETTINGS);
        answer(SETTINGS);
        answer(SETTINGS);
        assertEquals(true, api.change(signer, "retention_in_chat", true).value.retentionInChat.value);
        assertSent("PATCH", "/settings", "{\"retention_in_chat\":true}");
        api.change(signer, "retention_ttl_seconds", 2592000L);
        assertSent("PATCH", "/settings", "{\"retention_ttl_seconds\":2592000}");
        api.change(signer, "language", "en");
        assertSent("PATCH", "/settings", "{\"language\":\"en\"}");
    }

    private AetherError refusal() {
        AetherApi.Result<AetherApi.Self> result = api.self(signer);
        assertFalse(result.isSuccessful());
        assertNull(result.value);
        return result.error;
    }

    private void assertKind(AetherError.Kind kind, int status, String code) {
        refuse(status, code, "");
        assertEquals(code, kind, refusal().kind);
    }

    @Test
    public void mapsEveryRefusal() {
        assertKind(AetherError.Kind.BAD_REQUEST, 400, "bad_request");
        assertKind(AetherError.Kind.BAD_SIGNATURE, 401, "unsigned");
        assertKind(AetherError.Kind.UNKNOWN_DEVICE, 401, "unknown_device");
        assertKind(AetherError.Kind.BAD_SIGNATURE, 401, "bad_signature");
        assertKind(AetherError.Kind.BAD_SIGNATURE, 401, "replayed");
        assertKind(AetherError.Kind.NOT_FOUND, 404, "not_found");
        assertKind(AetherError.Kind.BAD_REQUEST, 405, "method_not_allowed");
        assertKind(AetherError.Kind.BAD_REQUEST, 413, "too_large");
        assertKind(AetherError.Kind.UPDATE_REQUIRED, 426, "update_required");
        assertKind(AetherError.Kind.SERVER, 500, "internal");
        assertKind(AetherError.Kind.SERVER, 503, "unavailable");

        refuse(403, "device_state", ",\"state\":\"no_connection\",\"link\":\"https://t.me/aetherBot?start=guide\"");
        AetherError error = refusal();
        assertEquals(AetherError.Kind.DEVICE_STATE, error.kind);
        assertEquals("no_connection", error.state);
        assertEquals("https://t.me/aetherBot?start=guide", error.link);
        assertNull(error.tier);
        assertEquals(0, error.retryAfterSeconds);

        refuse(403, "plan_required", ",\"tier\":\"plus\",\"link\":\"https://t.me/aetherBot?start=store\"");
        error = refusal();
        assertEquals(AetherError.Kind.PLAN_REQUIRED, error.kind);
        assertEquals("plus", error.tier);
        assertEquals("https://t.me/aetherBot?start=store", error.link);
        assertNull(error.state);

        refuse(429, "rate_limited", ",\"retry_after\":17");
        error = refusal();
        assertEquals(AetherError.Kind.RATE_LIMITED, error.kind);
        assertEquals(17, error.retryAfterSeconds);

        refuse(401, "clock_skew", ",\"server_time\":1764640000");
        refuse(401, "clock_skew", ",\"server_time\":1764640000");
        assertEquals(AetherError.Kind.BAD_SIGNATURE, refusal().kind);
    }

    @Test
    public void readsNoConnection() {
        server.fail(new SocketTimeoutException());
        assertEquals(AetherError.Kind.NETWORK, refusal().kind);
    }

    @Test
    public void aKeyThatCannotSignIsNotTheNetworksFault() {
        assertEquals(AetherError.Kind.KEY, api.self(new AetherHttp.Signer("d1", null)).error.kind);
    }

    @Test
    public void unknownCodesAreTheServersFault() {
        assertKind(AetherError.Kind.SERVER, 500, "something_new");
    }

    @Test
    public void aBrokenAnswerIsTheServersFault() {
        for (String body : new String[]{
                "{\"ok\":true}",
                "{\"ok\":true,\"data\":[]}",
                "{\"ok\":false}",
                "{\"data\":{\"device_id\":\"d1\",\"state\":\"active\"}}",
                "{\"ok\":true,\"data\":{}}",
                "{\"ok\":true,\"data\":{\"device_id\":\"d1\",\"state\":5}}",
        }) {
            server.answer(200, body);
            assertEquals(body, AetherError.Kind.SERVER, refusal().kind);
        }
        for (String data : new String[]{
                "{\"messages\":[],\"truncated\":false}",
                "{\"messages\":[],\"covered_max_id\":\"5\",\"truncated\":false}",
                "{\"messages\":{},\"covered_max_id\":5,\"truncated\":false}",
                "{\"messages\":[],\"covered_max_id\":99999999999,\"truncated\":false}",
                "{\"messages\":[" + MESSAGE.replace("1731603600", "\"soon\"") + "],\"covered_max_id\":5,\"truncated\":false}",
        }) {
            answer(data);
            AetherApi.Result<AetherApi.Window> result = api.deleted(signer, 1, 0, 5);
            assertFalse(data, result.isSuccessful());
            assertEquals(data, AetherError.Kind.SERVER, result.error.kind);
        }
    }

    @Test
    public void aBrokenRefusalStaysARefusal() {
        refuse(429, "rate_limited", ",\"retry_after\":\"soon\"");
        AetherError error = refusal();
        assertEquals(AetherError.Kind.RATE_LIMITED, error.kind);
        assertEquals(0, error.retryAfterSeconds);
    }

    @Test
    public void readsStoredEntities() {
        assertEquals(Collections.emptyList(), AetherMessage.parseEntities(null));
        List<AetherMessage.Entity> entities = AetherMessage.parseEntities(
                JsonParser.parseString("[{\"type\":\"something_new\",\"offset\":1,\"length\":2}]").getAsJsonArray());
        assertEquals("something_new", entities.get(0).type);
        assertNull(entities.get(0).url);
    }

    @Test
    public void knowsAHistoryWithNothingEarlier() {
        String version = "{\"text\":\"a\",\"entities\":[],\"media\":null,\"edited_at\":0,\"current\":";
        answer("{\"versions\":[],\"depth\":10,\"truncated\":false}");
        assertFalse(api.history(signer, 5, 6).value.hasEarlier());
        answer("{\"versions\":[" + version + "true}],\"depth\":10,\"truncated\":false}");
        assertFalse(api.history(signer, 5, 6).value.hasEarlier());
        answer("{\"versions\":[" + version + "true}," + version + "false}],\"depth\":10,\"truncated\":false}");
        assertTrue(api.history(signer, 5, 6).value.hasEarlier());
    }
}
