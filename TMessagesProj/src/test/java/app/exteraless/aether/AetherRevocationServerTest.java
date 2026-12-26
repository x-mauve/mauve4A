package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import app.exteraless.FakePreferences;

public class AetherRevocationServerTest {

    private static final long ME = 1;

    private final FakeKeys keys = new FakeKeys();
    private final FakeAether server = new FakeAether();
    private final AetherApi api = new AetherApi(server.http(() -> 1764633600L));
    /** Every look at the clock is a minute later. */
    private long now;
    private final AetherAccounts accounts = new AetherAccounts(new FakePreferences(), keys, () -> {
    }, 1, () -> now += 60_000);

    private void connect(String deviceId, String state) {
        accounts.onStarted(ME);
        keys.create(ME);
        accounts.onRegistered(ME, deviceId);
        server.answer(200, "{\"ok\":true,\"data\":{\"device_id\":\"" + deviceId + "\",\"state\":\"" + state + "\"}}");
        accounts.onSelf(ME, api.self(accounts.signer(ME)).value);
    }

    private AetherRevocationServer pass() {
        return AetherRevocationServer.of(accounts, api, ME);
    }

    private void refuse(int status, String code) {
        server.answer(status, "{\"ok\":false,\"error\":{\"code\":\"" + code + "\",\"message\":\"\",\"state\":\"blocked\"}}");
    }

    @Test
    public void thereIsNoneWithoutAccess() {
        assertNull(pass());
        connect("d1", "blocked");
        assertNull(pass());
        connect("d1", "active");
        assertNotNull(pass());
        accounts.onDisconnected(ME);
        assertNull(pass());
    }

    /** A phone that waits for a place may revoke the others. */
    @Test
    public void worksAtTheDeviceLimit() {
        connect("d1", "device_limit");
        assertNotNull(pass());
    }

    /** Nobody asked for these requests, so they are no reason to take the key of this phone away. */
    @Test
    public void refusedSignaturesDoNotCostTheKey() {
        connect("d1", "active");
        for (int i = 0; i < 3; i++) {
            refuse(401, "bad_signature");
            assertFalse(pass().devices().isSuccessful());
            refuse(401, "bad_signature");
            assertFalse(pass().revoke("d2").isSuccessful());
        }
        assertEquals(AetherState.CONNECTED, accounts.state(ME));
        assertEquals("d1", accounts.deviceId(ME));
        assertNotNull(accounts.signer(ME));
    }

    @Test
    public void tellsTheAccountItsState() {
        connect("d1", "active");
        refuse(403, "device_state");
        assertFalse(pass().devices().isSuccessful());
        assertEquals(AetherState.BLOCKED, accounts.state(ME));
    }

    @Test
    public void knowsThisPhoneAfterItConnectedAgain() {
        connect("d1", "active");
        AetherRevocationServer pass = pass();
        connect("d2", "active");
        assertTrue(pass.isThisPhone("d1"));
        assertTrue(pass.isThisPhone("d2"));
        assertFalse(pass.isThisPhone("d3"));
    }
}
