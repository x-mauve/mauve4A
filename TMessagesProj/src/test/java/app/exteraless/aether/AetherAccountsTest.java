package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.security.PrivateKey;

import app.exteraless.FakePreferences;

public class AetherAccountsTest {

    private static final long USER = 1;
    private static final long OTHER = 2;
    private static final String LINK = "https://t.me/aetherBot?start=s_connect";

    private final FakePreferences preferences = new FakePreferences();
    private final FakeKeys keys = new FakeKeys();
    private final FakeAether server = new FakeAether();
    private final AetherApi api = new AetherApi(server.http(() -> 1764633600L));
    private int changes;
    private long now = 1_000_000;
    private AetherAccounts accounts = start();

    /** What the next start of the app sees. */
    private AetherAccounts start() {
        return start(1);
    }

    private AetherAccounts start(int appVersion) {
        return new AetherAccounts(preferences, keys, () -> changes++, appVersion, () -> now);
    }

    private AetherApi.Self self(String deviceId, String state, String link) {
        server.answer(200, "{\"ok\":true,\"data\":{\"device_id\":\"" + deviceId + "\",\"state\":\"" + state + "\""
                + (link != null ? ",\"link\":\"" + link + "\"" : "") + "}}");
        return api.self(new AetherHttp.Signer(deviceId, FakeAether.privateKey())).value;
    }

    private AetherError error(int status, String code, String extra) {
        server.answer(status, "{\"ok\":false,\"error\":{\"code\":\"" + code + "\",\"message\":\"\"" + extra + "}}");
        return api.self(new AetherHttp.Signer("d1", FakeAether.privateKey())).error;
    }

    private AetherError error(String code) {
        return error(401, code, "");
    }

    /** About the key in use. */
    private void report(AetherError error) {
        accounts.report(USER, accounts.deviceId(USER), error);
    }

    private void register(long userId, String deviceId) {
        accounts.onStarted(userId);
        keys.create(userId);
        accounts.onRegistered(userId, deviceId);
    }

    private void reach(String state) {
        register(USER, "d1");
        accounts.onSelf(USER, self("d1", state, LINK));
    }

    @Test
    public void startsNotConnected() {
        assertEquals(AetherState.NOT_CONNECTED, accounts.state(USER));
        assertFalse(accounts.isActive(USER));
        assertNull(accounts.deviceId(USER));
        assertNull(accounts.signer(USER));
        assertNull(accounts.link(USER));
        assertNull(accounts.failure(USER));
    }

    @Test
    public void followsTheServer() {
        reach("active");
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
        assertTrue(accounts.isActive(USER));
        assertEquals("d1", accounts.signer(USER).deviceId);
        accounts.onSelf(USER, self("d1", "no_connection", LINK));
        assertEquals(AetherState.NO_CONNECTION, accounts.state(USER));
        assertFalse(accounts.isActive(USER));
        assertEquals(LINK, accounts.link(USER));
        accounts.onSelf(USER, self("d1", "blocked", null));
        assertEquals(AetherState.BLOCKED, accounts.state(USER));
        assertNull(accounts.link(USER));
        accounts.onSelf(USER, self("d1", "something_new", LINK));
        accounts.onSelf(USER, self("d1", "pending", null));
        assertEquals(AetherState.BLOCKED, accounts.state(USER));
        accounts.onSelf(USER, self("d1", "revoked", null));
        assertEquals(AetherState.REVOKED, accounts.state(USER));
        reach("no_account");
        assertEquals(AetherState.NO_ACCOUNT, accounts.state(USER));
        reach("device_limit");
        assertEquals(AetherState.DEVICE_LIMIT, accounts.state(USER));
        assertNotNull(accounts.signer(USER));
    }

    @Test
    public void remembersTheState() {
        reach("no_connection");
        accounts = start();
        assertEquals(AetherState.NO_CONNECTION, accounts.state(USER));
        assertEquals(LINK, accounts.link(USER));
        assertEquals("d1", accounts.signer(USER).deviceId);
    }

    /** The server forgets a device that isn't connected in ten minutes, so its key is of no use. */
    @Test
    public void keepsNoKeyThatTheServerRefuses() {
        for (String state : new String[]{"no_account", "revoked"}) {
            reach(state);
            assertNull(accounts.deviceId(USER));
            assertNull(accounts.signer(USER));
            assertNull(keys.get(USER));
        }
    }

    @Test
    public void connectingDoesNotSurviveARestart() {
        accounts.onStarted(USER);
        assertEquals(AetherState.CONNECTING, accounts.state(USER));
        assertEquals(AetherState.NOT_CONNECTED, start().state(USER));
    }

    @Test
    public void aRegisteredAttemptIsAskedAboutAfterARestart() {
        register(USER, "d1");
        assertEquals(AetherState.CONNECTING, accounts.state(USER));
        assertFalse(accounts.hasOpenAttempt(USER));
        accounts = start();
        assertEquals("d1", accounts.deviceId(USER));
        assertEquals(AetherState.NOT_CONNECTED, accounts.state(USER));
        assertTrue(accounts.hasOpenAttempt(USER));
    }

    @Test
    public void aSettledAttemptIsNotAskedAbout() {
        for (String state : new String[]{"active", "no_account", "no_connection", "blocked", "device_limit", "revoked"}) {
            reach(state);
            assertFalse(state, start().hasOpenAttempt(USER));
        }
    }

    /** Android restored the preferences on another phone. */
    @Test
    public void aMissingKeyIsRevoked() {
        reach("active");
        keys.delete(USER);
        accounts = start();
        assertEquals(AetherState.REVOKED, accounts.state(USER));
        assertFalse(accounts.isActive(USER));
        assertNull(accounts.signer(USER));
    }

    /** That phone never had access. */
    @Test
    public void aMissingKeyAtTheDeviceLimitIsNotConnected() {
        reach("device_limit");
        keys.delete(USER);
        assertEquals(AetherState.NOT_CONNECTED, start().state(USER));
    }

    @Test
    public void aNewKeyDoesNotBringTheOldStateBack() {
        reach("active");
        keys.delete(USER);
        accounts = start();
        register(USER, "d2");
        accounts = start();
        assertEquals(AetherState.REVOKED, accounts.state(USER));
        assertTrue(accounts.hasOpenAttempt(USER));
    }

    @Test
    public void aFailureComesBackToWhatWas() {
        reach("revoked");
        register(USER, "d2");
        accounts.onFailed(USER, AetherFailure.UNREACHABLE);
        assertEquals(AetherState.FAILED, accounts.state(USER));
        assertEquals(AetherFailure.UNREACHABLE, accounts.failure(USER));
        assertNull(accounts.deviceId(USER));
        assertNull(keys.get(USER));
        assertEquals(AetherState.REVOKED, start().state(USER));
    }

    @Test
    public void aBlockedBotIsAStateOfItsOwn() {
        reach("no_account");
        register(USER, "d1");
        accounts.onFailed(USER, null);
        assertEquals(AetherState.BOT_BLOCKED, accounts.state(USER));
        assertNull(accounts.failure(USER));
        assertNull(accounts.link(USER));
        accounts = start();
        assertEquals(AetherState.NO_ACCOUNT, accounts.state(USER));
        assertEquals(LINK, accounts.link(USER));
    }

    @Test
    public void errorsMoveTheState() {
        reach("active");
        report(error(403, "device_state", ",\"state\":\"no_connection\",\"link\":\"" + LINK + "\""));
        assertEquals(AetherState.NO_CONNECTION, accounts.state(USER));
        assertEquals(LINK, accounts.link(USER));
        reach("active");
        report(error("unknown_device"));
        assertEquals(AetherState.REVOKED, accounts.state(USER));
        assertNull(keys.get(USER));
        reach("active");
        report(error(426, "update_required", ""));
        assertEquals(AetherState.UPDATE_NEEDED, accounts.state(USER));
        assertFalse(accounts.isActive(USER));
    }

    @Test
    public void aKeyThatCannotSignIsRevoked() {
        reach("active");
        AetherHttp.Signer broken = new AetherHttp.Signer("d1", new BrokenKey());
        report(api.self(broken).error);
        // Once may be Keystore that was busy
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
        now += 60_000;
        report(api.self(broken).error);
        assertEquals(AetherState.REVOKED, accounts.state(USER));
        assertNull(accounts.signer(USER));
    }

    /** The page sends two requests at once, and a chat one after another. */
    @Test
    public void severalFailuresWithinAMomentAreOne() {
        reach("active");
        AetherHttp.Signer broken = new AetherHttp.Signer("d1", new BrokenKey());
        report(api.self(broken).error);
        report(api.self(broken).error);
        report(error("bad_signature"));
        now += 59_999;
        report(api.self(broken).error);
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
        assertNotNull(accounts.signer(USER));
    }

    @Test
    public void otherErrorsChangeNothing() {
        reach("active");
        server.fail(new IOException()).fail(new IOException());
        report(api.self(accounts.signer(USER)).error);
        report(error(429, "rate_limited", ",\"retry_after\":5"));
        report(error(500, "internal", ""));
        report(error(404, "not_found", ""));
        report(error(403, "plan_required", ",\"tier\":\"pro\""));
        report(error(400, "bad_request", ""));
        report(error(403, "device_state", ",\"state\":\"something_new\""));
        report(error(403, "device_state", ""));
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
    }

    /** One may be a clock that is being corrected. */
    @Test
    public void aSignatureIsRefusedTwice() {
        reach("active");
        report(error("bad_signature"));
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
        now += 60_000;
        report(error("bad_signature"));
        assertEquals(AetherState.REVOKED, accounts.state(USER));
    }

    @Test
    public void aRequestThatWorkedClearsTheDoubt() {
        reach("active");
        report(error("bad_signature"));
        report(null);
        now += 60_000;
        report(error("bad_signature"));
        accounts.onSelf(USER, self("d1", "active", null));
        now += 60_000;
        report(error("bad_signature"));
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
    }

    /** The bot is back in Telegram Business, or the server couldn't read the ban for a moment. */
    @Test
    public void isShutOutWhileThatCanPass() {
        assertFalse(accounts.isShutOut(USER));
        for (String state : new String[]{"no_connection", "blocked"}) {
            reach(state);
            assertTrue(state, accounts.isShutOut(USER));
            assertTrue(state, start().isShutOut(USER));
        }
        for (String state : new String[]{"active", "no_account", "device_limit", "revoked"}) {
            reach(state);
            assertFalse(state, accounts.isShutOut(USER));
        }
        reach("blocked");
        keys.unreadable = true;
        assertFalse(start().isShutOut(USER));
    }

    /** The phone waited at the limit for longer than the server keeps its registration. It never had access. */
    @Test
    public void aForgottenRegistrationIsNotRevoked() {
        reach("device_limit");
        report(error("unknown_device"));
        assertEquals(AetherState.NOT_CONNECTED, accounts.state(USER));
        assertNull(keys.get(USER));
    }

    @Test
    public void anUpdateOfTheAppAsksAgain() {
        reach("active");
        report(error(426, "update_required", ""));
        assertEquals(AetherState.UPDATE_NEEDED, start().state(USER));
        accounts = start(2);
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
        report(error(426, "update_required", ""));
        assertEquals(AetherState.UPDATE_NEEDED, accounts.state(USER));
        accounts.onSelf(USER, self("d1", "active", null));
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
    }

    @Test
    public void anOutdatedAppCannotConnect() {
        accounts.onStarted(USER);
        keys.create(USER);
        report(error(426, "update_required", ""));
        assertEquals(AetherState.UPDATE_NEEDED, accounts.state(USER));
        assertNull(keys.get(USER));
        assertEquals(AetherState.NOT_CONNECTED, start(2).state(USER));
    }

    @Test
    public void accountsDoNotMix() {
        reach("active");
        register(OTHER, "d2");
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
        assertEquals(AetherState.CONNECTING, accounts.state(OTHER));
        accounts.onFailed(OTHER, AetherFailure.EXPIRED);
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
        assertEquals("d1", accounts.signer(USER).deviceId);
        accounts.forget(OTHER);
        assertEquals(AetherState.CONNECTED, start().state(USER));
    }

    @Test
    public void disconnectingForgetsTheKey() {
        reach("active");
        accounts.onDisconnected(USER);
        assertEquals(AetherState.NOT_CONNECTED, accounts.state(USER));
        assertNull(accounts.deviceId(USER));
        assertNull(accounts.signer(USER));
        assertNull(keys.get(USER));
        assertEquals(AetherState.NOT_CONNECTED, start().state(USER));
    }

    @Test
    public void loggingOutForgetsEverything() {
        reach("no_connection");
        accounts.forget(USER);
        assertEquals(AetherState.NOT_CONNECTED, accounts.state(USER));
        assertNull(accounts.deviceId(USER));
        assertNull(accounts.link(USER));
        assertNull(keys.get(USER));
        assertTrue(preferences.getAll().isEmpty());
    }

    /** An answer to a request that left before the person disconnected. */
    @Test
    public void aLateAnswerDoesNotCount() {
        AetherApi.Self late = self("d1", "active", null);
        AetherError refused = error("unknown_device");
        AetherError revoked = error(403, "device_state", ",\"state\":\"revoked\"");
        reach("active");
        accounts.onDisconnected(USER);
        accounts.onSelf(USER, late);
        accounts.report(USER, "d1", refused);
        assertEquals(AetherState.NOT_CONNECTED, accounts.state(USER));
        register(USER, "d2");
        accounts.onSelf(USER, late);
        assertEquals(AetherState.CONNECTING, accounts.state(USER));
        accounts.onSelf(USER, self("d2", "active", null));
        accounts.report(USER, "d1", refused);
        accounts.report(USER, "d1", revoked);
        accounts.report(USER, "d1", error(426, "update_required", ""));
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
        assertEquals("d2", accounts.signer(USER).deviceId);
    }

    @Test
    public void tellsAboutChangesOnly() {
        accounts.onStarted(USER);
        assertEquals(1, changes);
        keys.create(USER);
        accounts.onRegistered(USER, "d1");
        assertEquals(1, changes);
        accounts.onSelf(USER, self("d1", "active", null));
        accounts.onSelf(USER, self("d1", "active", null));
        assertEquals(2, changes);
        report(error("unknown_device"));
        report(error("unknown_device"));
        assertEquals(3, changes);
        accounts.onDisconnected(USER);
        accounts.onDisconnected(USER);
        assertEquals(4, changes);
    }

    /** Is there, but can't sign. */
    private static final class BrokenKey implements PrivateKey {

        @Override
        public String getAlgorithm() {
            return "EC";
        }

        @Override
        public String getFormat() {
            return null;
        }

        @Override
        public byte[] getEncoded() {
            return null;
        }
    }
}
