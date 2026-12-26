package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import app.exteraless.FakePreferences;

public class AetherFeedSourceTest {

    private static final long ME = 1;
    private static final String NOTHING = "{\"ok\":true,\"data\":{\"events\":[],\"cursor\":\"c1\",\"has_more\":false}}";

    private final FakeKeys keys = new FakeKeys();
    private final FakeAether server = new FakeAether();
    private final AetherApi api = new AetherApi(server.http(() -> 1764633600L));
    private final AetherAccounts accounts = new AetherAccounts(new FakePreferences(), keys, () -> {
    }, 1, () -> 0);

    private void connect(String deviceId) {
        accounts.onStarted(ME);
        keys.create(ME);
        accounts.onRegistered(ME, deviceId);
        server.answer(200, "{\"ok\":true,\"data\":{\"device_id\":\"" + deviceId + "\",\"state\":\"active\"}}");
        accounts.onSelf(ME, api.self(accounts.signer(ME)).value);
    }

    @Test
    public void thereIsNoneWithoutAConnection() {
        assertNull(AetherFeedSource.of(accounts, api, ME));
        connect("d1");
        accounts.onDisconnected(ME);
        assertNull(AetherFeedSource.of(accounts, api, ME));
    }

    @Test
    public void asksTheServer() {
        connect("d1");
        server.answer(200, NOTHING);
        AetherApi.Result<AetherApi.Feed> result = AetherFeedSource.of(accounts, api, ME).page(null);
        assertTrue(result.isSuccessful());
        assertEquals("c1", result.value.cursor);
        assertEquals("d1", AetherFeedSource.of(accounts, api, ME).deviceId);
    }

    @Test
    public void tellsTheAccountWhatTheServerSaid() {
        connect("d1");
        server.answer(403, "{\"ok\":false,\"error\":{\"code\":\"device_state\",\"message\":\"\",\"state\":\"blocked\"}}");
        assertFalse(AetherFeedSource.of(accounts, api, ME).page(null).isSuccessful());
        assertEquals(AetherState.BLOCKED, accounts.state(ME));
    }

    @Test
    public void anAnswerAfterLoggingOutIsAFailure() {
        connect("d1");
        AetherFeedSource source = AetherFeedSource.of(accounts, api, ME);
        accounts.forget(ME);
        server.answer(200, NOTHING);
        assertFalse(source.page(null).isSuccessful());
    }

    @Test
    public void anAnswerToAnOldKeyIsAFailure() {
        connect("d1");
        AetherFeedSource source = AetherFeedSource.of(accounts, api, ME);
        connect("d2");
        server.answer(200, NOTHING);
        assertFalse(source.page(null).isSuccessful());
    }
}
