package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;

import app.exteraless.FakePreferences;

public class AetherOldKeysTest {

    private static final long USER = 1;

    private final FakePreferences preferences = new FakePreferences();
    private final FakeKeys keys = new FakeKeys();
    private final FakeAether server = new FakeAether();
    private final AetherApi api = new AetherApi(server.http(() -> 1764633600L));
    private AetherAccounts accounts;
    private AetherOldKeys oldKeys;

    public AetherOldKeysTest() {
        restart();
    }

    private void restart() {
        accounts = new AetherAccounts(preferences, keys, () -> {});
        oldKeys = new AetherOldKeys(preferences, accounts, keys, api);
    }

    private void reach(String deviceId, String state) {
        accounts.onStarted(USER);
        keys.create(USER);
        accounts.onRegistered(USER, deviceId);
        server.answer(200, "{\"ok\":true,\"data\":{\"device_id\":\"" + deviceId + "\",\"state\":\"" + state + "\"}}");
        accounts.onSelf(USER, api.self(accounts.signer(USER)).value);
        server.requests.clear();
    }

    private void refuse(int status, String code, String extra) {
        server.answer(status, "{\"ok\":false,\"error\":{\"code\":\"" + code + "\",\"message\":\"\"" + extra + "}}");
    }

    private void revoked() {
        server.answer(200, "{\"ok\":true,\"data\":{\"revoked\":true}}");
    }

    /** AetherHttp repeats a request once when the connection breaks. */
    private void breakConnection() {
        server.fail(new IOException()).fail(new IOException());
    }

    private void assertAsked(int index, String deviceId) {
        assertEquals("DELETE", server.requests.get(index).method());
        assertEquals("/native/v1/devices/" + deviceId, FakeAether.pathOf(server.requests.get(index)));
        assertEquals(deviceId, server.requests.get(index).header("X-Native-Key"));
    }

    @Test
    public void disconnectForgetsAtOnceAndRevokesLater() {
        reach("d1", "active");
        oldKeys.disconnect(USER);
        assertEquals(AetherState.NOT_CONNECTED, accounts.state(USER));
        assertNull(keys.get(USER));
        assertTrue(server.requests.isEmpty());

        breakConnection();
        oldKeys.send();
        assertFalse(oldKeys.isEmpty());
        assertEquals(1, keys.aside.size());

        restart();
        assertFalse(oldKeys.isEmpty());
        server.requests.clear();
        revoked();
        oldKeys.send();
        assertAsked(0, "d1");
        assertTrue(oldKeys.isEmpty());
        assertTrue(keys.aside.isEmpty());
        assertTrue(preferences.getAll().isEmpty());
        oldKeys.send();
        assertEquals(1, server.requests.size());
    }

    @Test
    public void onlyAcceptedStatesAreRevoked() {
        for (String state : new String[]{"revoked", "blocked", "no_connection", "no_account"}) {
            reach("d1", state);
            oldKeys.disconnect(USER);
            assertTrue(state, oldKeys.isEmpty());
            assertNull(state, keys.get(USER));
            assertEquals(state, AetherState.NOT_CONNECTED, accounts.state(USER));
        }
        oldKeys.send();
        assertTrue(server.requests.isEmpty());
    }

    @Test
    public void aKeyThatIsRefusedIsDone() {
        String[][] answers = {{"401", "unknown_device", ""}, {"403", "device_state", ",\"state\":\"revoked\""}};
        for (String[] answer : answers) {
            reach("d1", "active");
            oldKeys.disconnect(USER);
            refuse(Integer.parseInt(answer[0]), answer[1], answer[2]);
            oldKeys.send();
            assertTrue(answer[1], oldKeys.isEmpty());
            assertTrue(answer[1], keys.aside.isEmpty());
        }
    }

    @Test
    public void aBusyServerIsAskedAgain() {
        reach("d1", "active");
        oldKeys.disconnect(USER);
        refuse(429, "rate_limited", ",\"retry_after\":5");
        oldKeys.send();
        refuse(503, "unavailable", "");
        oldKeys.send();
        assertFalse(oldKeys.isEmpty());
        revoked();
        oldKeys.send();
        assertTrue(oldKeys.isEmpty());
    }

    @Test
    public void connectingAgainKeepsTheOldRevocation() {
        reach("d1", "active");
        oldKeys.disconnect(USER);
        reach("d2", "active");
        oldKeys.disconnect(USER);
        reach("d3", "active");
        assertEquals(2, keys.aside.size());
        revoked();
        revoked();
        oldKeys.send();
        assertEquals(2, server.requests.size());
        assertTrue(oldKeys.isEmpty());
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
        assertEquals("d3", accounts.signer(USER).deviceId);
        assertNotNull(keys.get(USER));
    }

    /** Without a connection every key would only wait for its own timeout. */
    @Test
    public void stopsAtTheFirstBrokenConnection() {
        reach("d1", "active");
        oldKeys.disconnect(USER);
        reach("d2", "active");
        oldKeys.disconnect(USER);
        breakConnection();
        oldKeys.send();
        assertEquals(2, server.requests.size());
        assertEquals(2, keys.aside.size());
    }

    /** Android restored the preferences on another phone. */
    @Test
    public void aLostKeyIsDone() {
        reach("d1", "active");
        oldKeys.disconnect(USER);
        keys.aside.clear();
        restart();
        oldKeys.send();
        assertTrue(oldKeys.isEmpty());
        assertTrue(server.requests.isEmpty());
    }

    /** Keystore fails now and then, and the revocation must not be lost with it. */
    @Test
    public void aKeyThatCannotBeReadIsKept() {
        reach("d1", "active");
        oldKeys.disconnect(USER);
        keys.unreadable = true;
        oldKeys.send();
        assertFalse(oldKeys.isEmpty());
        assertEquals(1, keys.aside.size());
        keys.unreadable = false;
        revoked();
        oldKeys.send();
        assertAsked(0, "d1");
        assertTrue(oldKeys.isEmpty());
    }

    /** After a logout nothing about the account stays, whatever the server says. */
    @Test
    public void loggingOutAsksOnlyOnce() {
        reach("d1", "active");
        String handle = oldKeys.setAside(USER);
        accounts.forget(USER);
        breakConnection();
        oldKeys.sendOnce(handle);
        assertAsked(0, "d1");
        assertTrue(oldKeys.isEmpty());
        assertTrue(keys.aside.isEmpty());
        assertTrue(preferences.getAll().isEmpty());
    }

    @Test
    public void thereIsNothingToRevokeWithoutAConnection() {
        assertNull(oldKeys.setAside(USER));
        reach("d1", "device_limit");
        assertNull(oldKeys.setAside(USER));
        assertTrue(oldKeys.isEmpty());
    }
}
