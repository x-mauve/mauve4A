package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import app.exteraless.FakePreferences;

public class AetherRevocationsTest {

    private static final long ME = 1;
    private static final long OTHER = 2;

    /** Four phones: d1 is this one. */
    private static final class FakeServer implements AetherRevocations.Server {
        final List<String> revoked = new ArrayList<>();
        final Set<String> gone = new HashSet<>();
        final Set<String> stuck = new HashSet<>();
        final JsonArray devices = new JsonArray();
        int listed;
        int asked;
        boolean failListing;
        boolean failRevoking;
        boolean offline;
        AetherApi.Result<Boolean> answer = AetherApi.Result.success(true);
        /** Instead of revoking anything. */
        AetherError refusal;
        /** Runs while the server is being asked for the list. */
        Runnable onListing = () -> {};

        FakeServer() {
            add("d1", "me", 50, true);
            add("d2", "a", 100, false);
            add("d3", "", 200, false);
            add("d4", "b", 300, false);
        }

        void add(String id, String ref, long createdAt, boolean current) {
            JsonObject device = new JsonObject();
            device.addProperty("device_id", id);
            device.addProperty("session_ref", ref);
            device.addProperty("created_at", createdAt);
            device.addProperty("current", current);
            devices.add(device);
        }

        @Override
        public boolean isThisPhone(String deviceId) {
            return deviceId.equals("d1");
        }

        @Override
        public AetherApi.Result<AetherDevices> devices() {
            listed++;
            onListing.run();
            if (failListing) {
                return AetherApi.Result.failure(AetherError.broken());
            }
            JsonArray left = new JsonArray();
            for (int i = 0; i < devices.size(); i++) {
                if (!gone.contains(devices.get(i).getAsJsonObject().get("device_id").getAsString())) {
                    left.add(devices.get(i));
                }
            }
            JsonObject json = new JsonObject();
            json.addProperty("limit", 5);
            json.add("devices", left);
            return AetherApi.Result.success(AetherDevices.parse(json));
        }

        @Override
        public AetherApi.Result<Boolean> revoke(String deviceId) {
            asked++;
            if (offline) {
                return noConnection(deviceId);
            }
            if (refusal != null) {
                return AetherApi.Result.failure(refusal);
            }
            if (failRevoking || stuck.contains(deviceId)) {
                return AetherApi.Result.failure(AetherError.broken());
            }
            revoked.add(deviceId);
            gone.add(deviceId);
            return answer;
        }
    }

    private static AetherApi.Result<Boolean> noConnection(String deviceId) {
        FakeAether aether = new FakeAether().fail(new IOException()).fail(new IOException());
        return new AetherApi(aether.http(() -> 0)).revoke(new AetherHttp.Signer("d1", FakeAether.privateKey()), deviceId);
    }

    private static AetherError refusal(int status, String code) {
        FakeAether aether = new FakeAether().answer(status, "{\"ok\":false,\"error\":{\"code\":\"" + code + "\",\"message\":\"\"}}");
        return new AetherApi(aether.http(() -> 0)).revoke(new AetherHttp.Signer("d1", FakeAether.privateKey()), "d2").error;
    }

    /** What a request gets when Keystore has the key but can't sign with it. */
    private static AetherError brokenKey() {
        return new AetherApi(new FakeAether().http(() -> 0)).revoke(new AetherHttp.Signer("d1", null), "d2").error;
    }

    private final FakePreferences preferences = new FakePreferences();
    private final AetherRevocations queue = new AetherRevocations(preferences);
    private final FakeServer server = new FakeServer();

    private void assertDone() {
        int listed = server.listed;
        queue.send(ME, server);
        assertEquals(listed, server.listed);
    }

    @Test
    public void nothingQueuedAsksNothing() {
        queue.send(ME, server);
        assertEquals(0, server.listed);
    }

    @Test
    public void revokesTheDeviceOfASession() {
        queue.addSession(ME, "a");
        queue.send(ME, server);
        assertEquals(List.of("d2"), server.revoked);
        queue.send(ME, server);
        assertEquals(1, server.listed);
    }

    @Test
    public void aSessionWithoutAKeyIsDone() {
        queue.addSession(ME, "zzz");
        queue.send(ME, server);
        assertEquals(1, server.listed);
        assertTrue(server.revoked.isEmpty());
        assertDone();
    }

    @Test
    public void anEmptyReferenceMatchesNothing() {
        queue.addSession(ME, "");
        queue.addSession(ME, null);
        queue.send(ME, server);
        assertTrue(server.revoked.isEmpty());
    }

    @Test
    public void neverRevokesThisDevice() {
        queue.addSession(ME, "me");
        queue.addOthers(ME, 1000);
        queue.addSince(ME, 0, 1000);
        queue.send(ME, server);
        assertEquals(List.of("d2", "d3", "d4"), server.revoked);
        assertDone();
    }

    /** The server's flag isn't the only thing that tells this phone apart. */
    @Test
    public void neverRevokesThisDeviceWithoutTheFlag() {
        server.devices.get(0).getAsJsonObject().remove("current");
        queue.addSession(ME, "me");
        queue.addOthers(ME, 1000);
        queue.addSince(ME, 0, 1000);
        queue.send(ME, server);
        assertEquals(List.of("d2", "d3", "d4"), server.revoked);
    }

    @Test
    public void revokesAllOthersWithoutAReferenceToo() {
        queue.addOthers(ME, 250);
        queue.send(ME, server);
        assertEquals(List.of("d2", "d3"), server.revoked);
        assertDone();
    }

    @Test
    public void revokesWhatADeniedLoginConnected() {
        queue.addSince(ME, 270, 1000);
        queue.send(ME, server);
        assertEquals(List.of("d4"), server.revoked);
    }

    /** The clocks of Telegram and Aether may differ by a minute. */
    @Test
    public void aDeniedLoginMayHaveADifferentClock() {
        queue.addSince(ME, 361, 1000);
        queue.send(ME, server);
        assertTrue(server.revoked.isEmpty());
        queue.addSince(ME, 330, 1000);
        queue.send(ME, server);
        assertEquals(List.of("d4"), server.revoked);
    }

    /** What connects after the denied login was ended is somebody else, even if the revocation goes out much later. */
    @Test
    public void sparesWhatConnectedAfterTheDenial() {
        queue.addSince(ME, 170, 250);
        queue.send(ME, server);
        assertEquals(List.of("d3"), server.revoked);
    }

    /** Between two denied logins the person may have connected a phone of their own. */
    @Test
    public void deniedLoginsAreNotOneLongLogin() {
        server.add("d5", "", 500, false);
        queue.addSince(ME, 90, 120);
        queue.addSince(ME, 450, 600);
        queue.send(ME, server);
        assertEquals(List.of("d2", "d5"), server.revoked);
    }

    @Test
    public void keepsWhatCouldNotBeSent() {
        server.failRevoking = true;
        queue.addSession(ME, "a");
        queue.send(ME, server);
        server.failRevoking = false;
        new AetherRevocations(preferences).send(ME, server);
        assertEquals(List.of("d2"), server.revoked);
    }

    @Test
    public void keepsEverythingWithoutAList() {
        server.failListing = true;
        queue.addSession(ME, "zzz");
        queue.addOthers(ME, 250);
        queue.send(ME, server);
        server.failListing = false;
        queue.send(ME, server);
        assertEquals(List.of("d2", "d3"), server.revoked);
        assertDone();
    }

    /** One device that can't be revoked holds up neither the others nor their entries. */
    @Test
    public void keepsOnlyWhatFailed() {
        server.stuck.add("d2");
        queue.addSession(ME, "a");
        queue.addSession(ME, "b");
        queue.send(ME, server);
        assertEquals(List.of("d4"), server.revoked);
        server.stuck.clear();
        server.add("d6", "b", 400, false);
        queue.send(ME, server);
        assertEquals(List.of("d4", "d2"), server.revoked);
    }

    /** Without a connection every device would only wait for its own timeout. */
    @Test
    public void stopsAtTheFirstBrokenConnection() {
        server.offline = true;
        queue.addOthers(ME, 1000);
        queue.send(ME, server);
        assertEquals(1, server.asked);
        server.offline = false;
        queue.send(ME, server);
        assertEquals(List.of("d2", "d3", "d4"), server.revoked);
        assertDone();
    }

    /** These would meet the next device too, and enough of them cost this phone its own key. */
    @Test
    public void stopsWhenThisPhoneIsRefused() {
        List<AetherError> refusals = List.of(brokenKey(), refusal(401, "bad_signature"), refusal(401, "unknown_device"),
                refusal(403, "device_state"), refusal(426, "update_required"), refusal(429, "rate_limited"));
        queue.addOthers(ME, 1000);
        for (AetherError refusal : refusals) {
            server.asked = 0;
            server.refusal = refusal;
            queue.send(ME, server);
            assertEquals(refusal.kind.name(), 1, server.asked);
        }
        server.refusal = null;
        queue.send(ME, server);
        assertEquals(List.of("d2", "d3", "d4"), server.revoked);
        assertDone();
    }

    @Test
    public void goesOnWhenOnlyOneDeviceIsRefused() {
        queue.addOthers(ME, 1000);
        for (AetherError refusal : List.of(refusal(400, "bad_request"), refusal(500, "internal"))) {
            server.asked = 0;
            server.refusal = refusal;
            queue.send(ME, server);
            assertEquals(refusal.kind.name(), 3, server.asked);
        }
    }

    @Test
    public void asksOnceAboutADeviceThatIsQueuedTwice() {
        queue.addSession(ME, "a");
        queue.addOthers(ME, 150);
        queue.send(ME, server);
        assertEquals(1, server.asked);
        assertDone();
    }

    @Test
    public void aDeviceThatIsGoneIsDone() {
        // AetherApi already reads NOT_FOUND as revoked, see AetherApiTest
        server.answer = AetherApi.Result.success(false);
        queue.addSession(ME, "a");
        queue.send(ME, server);
        assertEquals(1, server.asked);
        assertDone();
    }

    @Test
    public void whatComesDuringAPassWaitsForTheNext() {
        server.onListing = () -> queue.addSession(ME, "b");
        queue.addSession(ME, "a");
        queue.send(ME, server);
        assertEquals(List.of("d2"), server.revoked);
        server.onListing = () -> {};
        queue.send(ME, server);
        assertEquals(List.of("d2", "d4"), server.revoked);
        assertDone();
    }

    /** Whoever comes during a pass doesn't wait for it: threads are few, and an answer may take long. */
    @Test(timeout = 10_000)
    public void aSecondPassIsLeftToTheFirst() {
        FakeServer second = new FakeServer();
        server.onListing = () -> {
            server.onListing = () -> {};
            queue.addSession(ME, "b");
            Thread thread = new Thread(() -> queue.send(ME, second));
            thread.start();
            try {
                thread.join();
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
            assertEquals(0, second.listed);
        };
        queue.addSession(ME, "a");
        queue.send(ME, server);
        assertEquals(List.of("d2"), server.revoked);
        // It may have a newer key
        assertEquals(List.of("d4"), second.revoked);
        assertDone();
    }

    /** One account must not wait for the server of another. */
    @Test(timeout = 10_000)
    public void accountsDoNotWaitForEachOther() {
        FakeServer other = new FakeServer();
        server.onListing = () -> {
            Thread thread = new Thread(() -> queue.send(OTHER, other));
            thread.start();
            try {
                thread.join();
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
            assertEquals(List.of("d4"), other.revoked);
        };
        queue.addSession(ME, "a");
        queue.addSession(OTHER, "b");
        queue.send(ME, server);
        assertEquals(List.of("d2"), server.revoked);
    }

    @Test
    public void accountsDoNotMix() {
        queue.addSession(OTHER, "a");
        queue.addOthers(OTHER, 1000);
        queue.send(ME, server);
        assertEquals(0, server.listed);
        queue.addSession(ME, "b");
        queue.send(ME, server);
        assertEquals(List.of("d4"), server.revoked);
        queue.send(OTHER, server);
        assertEquals(new HashSet<>(Arrays.asList("d2", "d3", "d4")), new HashSet<>(server.revoked));
    }

    @Test
    public void loggingOutForgetsTheQueue() {
        queue.addSession(ME, "a");
        queue.addOthers(ME, 250);
        queue.addSession(OTHER, "b");
        queue.onLogout(ME);
        queue.send(ME, server);
        assertEquals(0, server.listed);
        queue.send(OTHER, server);
        assertEquals(List.of("d4"), server.revoked);
        assertEquals(Collections.emptyMap(), preferences.getAll());
    }

    /** A pass that is still running must not bring back or go on with what the logout has erased. */
    @Test
    public void loggingOutDuringAPassEndsIt() {
        server.onListing = () -> queue.onLogout(ME);
        server.failRevoking = true;
        queue.addSession(ME, "a");
        queue.send(ME, server);
        assertEquals(0, server.asked);
        assertEquals(Collections.emptyMap(), preferences.getAll());
    }
}
