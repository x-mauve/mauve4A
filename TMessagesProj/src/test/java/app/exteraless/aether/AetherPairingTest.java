package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonParser;

import org.junit.Test;

import java.io.IOException;
import java.security.PrivateKey;
import java.util.ArrayList;
import java.util.List;

import okhttp3.Request;

import app.exteraless.FakePreferences;

public class AetherPairingTest {

    private static final long USER = 1;
    private static final long OTHER = 2;
    private static final String BOT = "aetherBot";

    private final FakePreferences preferences = new FakePreferences();
    private final FakeKeys keys = new FakeKeys();
    private final FakeAether server = new FakeAether();
    private final AetherApi api = new AetherApi(server.http(() -> 1764633600L));
    private final FakeClock clock = new FakeClock();
    private final FakeTelegram telegram = new FakeTelegram();
    private AetherAccounts accounts = start();
    private AetherOldKeys oldKeys = new AetherOldKeys(preferences, accounts, keys, api);
    private AetherPairing pairing = new AetherPairing(accounts, keys, oldKeys, BOT, clock);

    private AetherAccounts start() {
        return new AetherAccounts(preferences, keys, () -> {});
    }

    private void restart() {
        accounts = start();
        oldKeys = new AetherOldKeys(preferences, accounts, keys, api);
        pairing = new AetherPairing(accounts, keys, oldKeys, BOT, clock);
    }

    private static final class FakeClock implements AetherPairing.Clock {

        final List<Long> sleeps = new ArrayList<>();
        long now = 1_000_000;

        @Override
        public long now() {
            return now;
        }

        @Override
        public void sleep(long millis) {
            sleeps.add(millis);
            now += millis;
        }
    }

    private static final class FakeTelegram implements AetherPairing.Telegram {

        final List<String> sent = new ArrayList<>();
        String sessionRef = "0123456789abcdef";
        AetherPairing.Sent result = AetherPairing.Sent.OK;
        Runnable onSend = () -> {};

        @Override
        public String sessionRef() {
            return sessionRef;
        }

        @Override
        public AetherPairing.Sent start(String bot, String startParam) {
            sent.add(bot + " " + startParam);
            onSend.run();
            return result;
        }
    }

    /** Asks as the app does, with the key the attempt has made. */
    private AetherPairing.Server server(long userId) {
        return new AetherPairing.Server() {
            @Override
            public AetherApi.Result<AetherApi.Registration> register(String publicKey, String sessionRef) {
                return api.register(new AetherHttp.Signer("", keys.get(userId)), publicKey, "Pixel 8", "1.0.0", sessionRef, "en");
            }

            @Override
            public AetherApi.Result<AetherApi.Self> self() {
                return api.self(accounts.signer(userId));
            }
        };
    }

    private void run() {
        pairing.run(USER, server(USER), telegram);
    }

    private FakeAether answer(String data) {
        return server.answer(200, "{\"ok\":true,\"data\":" + data + "}");
    }

    private void refuse(int status, String code) {
        server.answer(status, "{\"ok\":false,\"error\":{\"code\":\"" + code + "\",\"message\":\"\"}}");
    }

    private void registered(String deviceId, String bot) {
        answer("{\"device_id\":\"" + deviceId + "\",\"code\":\"abc\",\"code_expires_in\":120,\"bot\":\"" + bot + "\",\"start_param\":\"n_abc\"}");
    }

    private void registered() {
        registered("d1", BOT);
    }

    private void self(String deviceId, String state) {
        answer("{\"device_id\":\"" + deviceId + "\",\"state\":\"" + state + "\"}");
    }

    private void self(String state) {
        self("d1", state);
    }

    /** AetherHttp repeats a request once when the connection breaks. */
    private void breakConnection() {
        server.fail(new IOException()).fail(new IOException());
    }

    private void assertFailed(AetherFailure failure) {
        assertEquals(AetherState.FAILED, accounts.state(USER));
        assertEquals(failure, accounts.failure(USER));
    }

    @Test
    public void connects() {
        registered();
        self("pending");
        self("pending");
        self("active");
        run();
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
        assertEquals("d1", accounts.signer(USER).deviceId);
        assertEquals(List.of("aetherBot n_abc"), telegram.sent);
        assertEquals(4, server.requests.size());
        assertEquals("0123456789abcdef", JsonParser.parseString(server.body(0)).getAsJsonObject().get("session_ref").getAsString());
    }

    @Test
    public void saysThatItIsConnecting() {
        registered();
        self("active");
        telegram.onSend = () -> assertEquals(AetherState.CONNECTING, accounts.state(USER));
        run();
        assertEquals(1, telegram.sent.size());
    }

    @Test
    public void asksOftenThenSlower() {
        registered();
        for (int i = 0; i < 12; i++) {
            self("pending");
        }
        self("active");
        run();
        assertEquals(List.of(1000L, 1000L, 1000L, 1000L, 1000L, 1000L, 1000L, 1000L, 1000L, 1000L, 3000L, 3000L, 3000L), clock.sleeps);
    }

    @Test
    public void givesUpWhenTheCodeExpires() {
        registered();
        for (int i = 0; i < 200; i++) {
            self("pending");
        }
        long before = clock.now;
        run();
        assertFailed(AetherFailure.EXPIRED);
        long waited = clock.now - before;
        assertTrue(String.valueOf(waited), waited >= 120_000 && waited <= 123_000);
    }

    /** Android may freeze the app during a request and wake it up when the code is long gone. */
    @Test
    public void asksOnceMoreAfterTheCodeExpired() {
        registered();
        self("pending");
        self("active");
        AetherPairing.Server real = server(USER);
        pairing.run(USER, new AetherPairing.Server() {
            @Override
            public AetherApi.Result<AetherApi.Registration> register(String publicKey, String sessionRef) {
                return real.register(publicKey, sessionRef);
            }

            @Override
            public AetherApi.Result<AetherApi.Self> self() {
                clock.now += 600_000;
                return real.self();
            }
        }, telegram);
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
    }

    @Test
    public void aRestartedServerIsAFailure() {
        registered();
        refuse(401, "unknown_device");
        run();
        assertFailed(AetherFailure.EXPIRED);
        assertEquals(1, clock.sleeps.size());
    }

    @Test
    public void aShortBreakIsNotAFailure() {
        registered();
        breakConnection();
        breakConnection();
        refuse(429, "rate_limited");
        self("active");
        run();
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
    }

    @Test
    public void withoutTheServerNothingIsSent() {
        breakConnection();
        run();
        assertFailed(AetherFailure.UNREACHABLE);
        assertTrue(telegram.sent.isEmpty());
    }

    @Test
    public void anotherBotIsRefused() {
        registered("d1", "anotherBot");
        run();
        assertFailed(AetherFailure.UNREACHABLE);
        assertTrue(telegram.sent.isEmpty());
    }

    @Test
    public void theCaseOfTheBotDoesNotMatter() {
        registered("d1", "AetherBOT");
        self("active");
        run();
        assertEquals(List.of("aetherBot n_abc"), telegram.sent);
    }

    @Test
    public void aBlockedBotHasItsOwnState() {
        registered();
        telegram.result = AetherPairing.Sent.BOT_BLOCKED;
        run();
        assertEquals(AetherState.BOT_BLOCKED, accounts.state(USER));
        assertEquals(1, server.requests.size());
    }

    @Test
    public void aCodeThatWasNotSent() {
        registered();
        telegram.result = AetherPairing.Sent.FAILED;
        run();
        assertFailed(AetherFailure.NOT_DELIVERED);
        assertEquals(1, server.requests.size());
    }

    @Test
    public void endsInEveryServerState() {
        String[] states = {"no_account", "no_connection", "blocked", "device_limit"};
        AetherState[] expected = {AetherState.NO_ACCOUNT, AetherState.NO_CONNECTION, AetherState.BLOCKED, AetherState.DEVICE_LIMIT};
        for (int i = 0; i < states.length; i++) {
            registered();
            self(states[i]);
            run();
            assertEquals(expected[i], accounts.state(USER));
            accounts.forget(USER);
        }
    }

    @Test
    public void anOutdatedAppIsTold() {
        refuse(426, "update_required");
        run();
        assertEquals(AetherState.UPDATE_NEEDED, accounts.state(USER));
        assertNull(keys.get(USER));
        registered();
        refuse(426, "update_required");
        run();
        assertEquals(AetherState.UPDATE_NEEDED, accounts.state(USER));
        assertNull(accounts.deviceId(USER));
    }

    @Test
    public void worksWithoutASessionReference() {
        telegram.sessionRef = null;
        registered();
        self("active");
        run();
        assertEquals("", JsonParser.parseString(server.body(0)).getAsJsonObject().get("session_ref").getAsString());
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
    }

    @Test
    public void aFailedAttemptLeavesNoKey() {
        registered();
        telegram.result = AetherPairing.Sent.FAILED;
        run();
        assertNull(keys.get(USER));
        assertNull(accounts.deviceId(USER));
    }

    @Test
    public void aNewAttemptReplacesTheKey() {
        registered();
        self("device_limit");
        run();
        Object first = keys.get(USER);
        assertNotNull(first);
        registered("d2", BOT);
        self("d2", "active");
        run();
        assertNotNull(keys.get(USER));
        assertNotEquals(first, keys.get(USER));
        assertEquals("d2", accounts.deviceId(USER));
    }

    /** A tap that is late, or a page that shows an old state. */
    @Test
    public void aConnectedAccountKeepsItsKey() {
        registered();
        self("active");
        run();
        Object key = keys.get(USER);
        run();
        assertEquals(key, keys.get(USER));
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
        assertEquals(2, server.requests.size());
    }

    @Test
    public void withoutAKeyNothingIsAsked() {
        AetherKeys noKeys = new AetherKeys() {
            @Override
            public String create(long userId) {
                return null;
            }

            @Override
            public PrivateKey get(long userId) {
                return null;
            }

            @Override
            public void delete(long userId) {
            }

            @Override
            public String setAside(long userId) {
                return null;
            }

            @Override
            public PrivateKey aside(String handle) {
                return null;
            }

            @Override
            public boolean isLost(String handle) {
                return true;
            }

            @Override
            public void deleteAside(String handle) {
            }
        };
        new AetherPairing(accounts, noKeys, oldKeys, BOT, clock).run(USER, server(USER), telegram);
        assertFailed(AetherFailure.UNREACHABLE);
        assertTrue(server.requests.isEmpty());
    }

    @Test
    public void ignoresASecondTap() {
        registered();
        self("active");
        telegram.onSend = this::run;
        run();
        assertEquals(1, telegram.sent.size());
        assertEquals(2, server.requests.size());
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
    }

    @Test
    public void twoAccountsConnectAtOnce() {
        registered();
        registered("d2", BOT);
        self("d2", "no_account");
        self("active");
        FakeTelegram otherTelegram = new FakeTelegram();
        telegram.onSend = () -> pairing.run(OTHER, server(OTHER), otherTelegram);
        run();
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
        assertEquals("d1", accounts.deviceId(USER));
        assertEquals(AetherState.NO_ACCOUNT, accounts.state(OTHER));
        assertEquals(1, otherTelegram.sent.size());
    }

    /** The bot may have taken the code while the phone had no connection, and the phone counts at the limit then. */
    @Test
    public void anAttemptWithoutAnEndIsRevokedLater() {
        registered();
        for (int i = 0; i < 200; i++) {
            breakConnection();
        }
        run();
        assertFailed(AetherFailure.EXPIRED);
        assertNull(keys.get(USER));
        assertRevoked("d1");
    }

    @Test
    public void aCodeThatMayHaveArrivedIsRevokedLater() {
        registered();
        telegram.result = AetherPairing.Sent.FAILED;
        run();
        assertRevoked("d1");
    }

    @Test
    public void anAttemptThatTheServerEndedIsNotRevoked() {
        registered();
        refuse(401, "unknown_device");
        run();
        assertTrue(oldKeys.isEmpty());

        registered();
        for (int i = 0; i < 200; i++) {
            self("pending");
        }
        run();
        assertFailed(AetherFailure.EXPIRED);
        assertTrue(oldKeys.isEmpty());
    }

    @Test
    public void anAttemptBeforeARestartIsRevokedWhenNobodyAnswers() {
        closeAfterSending();
        breakConnection();
        pairing.resume(USER, server(USER));
        assertEquals(AetherState.NOT_CONNECTED, accounts.state(USER));
        assertRevoked("d1");
    }

    private void assertRevoked(String deviceId) {
        assertFalse(oldKeys.isEmpty());
        server.clearAnswers();
        answer("{\"revoked\":true}");
        oldKeys.send();
        Request last = server.requests.get(server.requests.size() - 1);
        assertEquals("DELETE", last.method());
        assertEquals("/native/v1/devices/" + deviceId, FakeAether.pathOf(last));
        assertTrue(oldKeys.isEmpty());
        assertTrue(keys.aside.isEmpty());
    }

    /** Logging out in the middle ends the attempt. */
    @Test
    public void stopsWhenTheAccountIsForgotten() {
        registered();
        telegram.onSend = () -> accounts.forget(USER);
        run();
        assertEquals(1, server.requests.size());
        assertEquals(AetherState.NOT_CONNECTED, accounts.state(USER));
        assertNull(keys.get(USER));
    }

    private void closeAfterSending() {
        registered();
        accounts.onStarted(USER);
        String publicKey = keys.create(USER);
        accounts.onRegistered(USER, server(USER).register(publicKey, "").value.deviceId);
        restart();
    }

    @Test
    public void resumesOnce() {
        closeAfterSending();
        self("active");
        pairing.resume(USER, server(USER));
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
        pairing.resume(USER, server(USER));
        assertEquals(2, server.requests.size());
        assertTrue(clock.sleeps.isEmpty());
    }

    @Test
    public void anUnfinishedAttemptIsForgottenAfterARestart() {
        closeAfterSending();
        self("pending");
        pairing.resume(USER, server(USER));
        assertEquals(AetherState.NOT_CONNECTED, accounts.state(USER));
        assertNull(keys.get(USER));
        assertFalse(accounts.hasOpenAttempt(USER));

        closeAfterSending();
        breakConnection();
        pairing.resume(USER, server(USER));
        assertEquals(AetherState.NOT_CONNECTED, accounts.state(USER));
        assertNull(keys.get(USER));

        closeAfterSending();
        refuse(401, "unknown_device");
        pairing.resume(USER, server(USER));
        assertEquals(AetherState.NOT_CONNECTED, accounts.state(USER));
        assertNull(keys.get(USER));
    }

    @Test
    public void resumeAsksNothingWithoutAnAttempt() {
        pairing.resume(USER, server(USER));
        assertTrue(server.requests.isEmpty());
    }

    /** The person taps Connect while the question about the old attempt is on its way. */
    @Test
    public void aTapWinsOverResuming() {
        closeAfterSending();
        AetherPairing.Server slow = new AetherPairing.Server() {
            @Override
            public AetherApi.Result<AetherApi.Registration> register(String publicKey, String sessionRef) {
                throw new AssertionError();
            }

            @Override
            public AetherApi.Result<AetherApi.Self> self() {
                AetherHttp.Signer old = accounts.signer(USER);
                registered("d2", BOT);
                AetherPairingTest.this.self("d2", "active");
                run();
                AetherPairingTest.this.self("pending");
                return api.self(old);
            }
        };
        pairing.resume(USER, slow);
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
        assertEquals("d2", accounts.deviceId(USER));
        assertNotNull(keys.get(USER));
        // The bot may have connected the first key too
        assertRevoked("d1");
    }

    /** Keystore may be busy when the app starts, and then a good connection must not look like a broken attempt. */
    @Test
    public void aKeyThatCannotBeReadIsNotAnAttempt() {
        registered();
        self("active");
        run();
        restart();
        keys.unreadable = true;
        pairing.resume(USER, server(USER));
        assertEquals(2, server.requests.size());
        assertTrue(oldKeys.isEmpty());
        keys.unreadable = false;
        assertEquals(AetherState.CONNECTED, accounts.state(USER));
        assertEquals("d1", accounts.signer(USER).deviceId);
    }

    /** The page says "revoked" while the key can't be read, and the person connects again. */
    @Test
    public void theKeyThatCouldNotBeReadIsRevokedLater() {
        registered();
        self("active");
        run();
        restart();
        keys.unreadable = true;
        registered("d2", "anotherBot");
        pairing.run(USER, new AetherPairing.Server() {
            @Override
            public AetherApi.Result<AetherApi.Registration> register(String publicKey, String sessionRef) {
                keys.unreadable = false;
                return server(USER).register(publicKey, sessionRef);
            }

            @Override
            public AetherApi.Result<AetherApi.Self> self() {
                throw new AssertionError();
            }
        }, telegram);
        assertRevoked("d1");
    }
}
