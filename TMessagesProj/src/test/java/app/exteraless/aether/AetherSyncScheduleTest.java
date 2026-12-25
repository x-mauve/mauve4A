package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static java.util.concurrent.TimeUnit.HOURS;
import static java.util.concurrent.TimeUnit.MINUTES;
import static java.util.concurrent.TimeUnit.SECONDS;
import static app.exteraless.aether.AetherSyncSchedule.Reason.CONNECTED;
import static app.exteraless.aether.AetherSyncSchedule.Reason.DELETED;
import static app.exteraless.aether.AetherSyncSchedule.Reason.NETWORK;
import static app.exteraless.aether.AetherSyncSchedule.Reason.RESUME;
import static app.exteraless.aether.AetherSyncSchedule.Reason.START;
import static app.exteraless.aether.AetherSyncSchedule.Reason.TAP;
import static app.exteraless.aether.AetherSyncSchedule.Reason.TIMER;

import org.junit.Test;

import java.net.SocketTimeoutException;
import java.util.Set;

import app.exteraless.aether.AetherSync.Pass;
import app.exteraless.aether.AetherSyncStatus.Kind;

public class AetherSyncScheduleTest {

    private static final long REGULAR = MINUTES.toMillis(15);

    private final AetherSyncSchedule schedule = new AetherSyncSchedule();

    private static Pass empty() {
        return new Pass(Set.of(), false, null);
    }

    private static Pass brought(long peer) {
        return new Pass(Set.of(peer), false, null);
    }

    private static Pass failed(FakeAether server) {
        AetherApi api = new AetherApi(server.http(() -> 1764633600L));
        return new Pass(Set.of(), false, api.sync(new AetherHttp.Signer("d1", FakeAether.privateKey()), null).error);
    }

    private static Pass noConnection() {
        return failed(new FakeAether().fail(new SocketTimeoutException()));
    }

    private static Pass serverFailed() {
        return failed(new FakeAether().answer(500, "{\"ok\":false,\"error\":{\"code\":\"internal\",\"message\":\"\"}}"));
    }

    private static Pass rateLimited(int seconds) {
        return failed(new FakeAether().answer(429, "{\"ok\":false,\"error\":{\"code\":\"rate_limited\",\"message\":\"\",\"retry_after\":" + seconds + "}}"));
    }

    @Test
    public void aDeletionWaitsForTheServer() {
        assertEquals(3_000, schedule.delay(DELETED, 0));
        assertEquals(15_000, schedule.finished(DELETED, empty(), 0));
        assertEquals(REGULAR, schedule.finished(DELETED, empty(), 0));
    }

    @Test
    public void theNextDeletionGetsItsOwnSecondLook() {
        schedule.delay(DELETED, 0);
        schedule.finished(DELETED, empty(), 3_000);
        schedule.finished(DELETED, empty(), 18_000);
        schedule.delay(DELETED, 60_000);
        assertEquals(15_000, schedule.finished(DELETED, empty(), 63_000));
    }

    @Test
    public void aDeletionThatArrivedNeedsNoSecondLook() {
        schedule.delay(DELETED, 0);
        assertEquals(REGULAR, schedule.finished(DELETED, brought(7), 0));
    }

    @Test
    public void nobodyLooksTwiceWithoutADeletion() {
        assertEquals(REGULAR, schedule.finished(TIMER, empty(), 0));
    }

    @Test
    public void backsOff() {
        long[] pauses = {SECONDS.toMillis(30), MINUTES.toMillis(2), MINUTES.toMillis(10), HOURS.toMillis(1), HOURS.toMillis(1)};
        for (long pause : pauses) {
            assertEquals(pause, schedule.finished(TIMER, serverFailed(), 0));
        }
        assertEquals(REGULAR, schedule.finished(TIMER, empty(), 0));
        assertEquals(pauses[0], schedule.finished(TIMER, serverFailed(), 0));
    }

    /** Every deletion would ask a server that is down otherwise. */
    @Test
    public void aDeletionRespectsThePause() {
        schedule.finished(TIMER, serverFailed(), 0);
        assertEquals(29_000, schedule.delay(DELETED, 1_000));
        assertEquals(3_000, schedule.delay(DELETED, 29_500));
    }

    @Test
    public void waitsAsLongAsTheServerSays() {
        assertEquals(90_000, schedule.finished(TIMER, rateLimited(90), 0));
        for (AetherSyncSchedule.Reason reason : AetherSyncSchedule.Reason.values()) {
            assertEquals(reason.name(), 80_000, schedule.delay(reason, 10_000));
        }
        assertEquals(0, schedule.delay(TAP, 90_000));
    }

    @Test
    public void theNetworkCutsThePauseShort() {
        for (int i = 0; i < 4; i++) {
            schedule.finished(TIMER, noConnection(), 0);
        }
        assertEquals(0, schedule.delay(NETWORK, 1_000));
        assertEquals(0, schedule.delay(TAP, 1_000));
    }

    @Test
    public void theNetworkDoesNotHelpABrokenServer() {
        schedule.finished(TIMER, serverFailed(), 0);
        assertEquals(29_000, schedule.delay(NETWORK, 1_000));
        assertEquals(0, schedule.delay(TAP, 1_000));
    }

    @Test
    public void tappingIsLimited() {
        assertEquals(0, schedule.delay(TAP, 0));
        assertEquals(-1, schedule.delay(TAP, 9_999));
        assertEquals(0, schedule.delay(TAP, 10_000));
    }

    @Test
    public void comingBackIsLimited() {
        assertEquals(0, schedule.delay(RESUME, 0));
        schedule.finished(RESUME, empty(), 1_000);
        assertEquals(-1, schedule.delay(RESUME, 60_999));
        assertEquals(-1, schedule.delay(START, 5_000));
        assertEquals(-1, schedule.delay(NETWORK, 5_000));
        assertEquals(0, schedule.delay(RESUME, 61_000));
    }

    /** An hour is too long for somebody who has opened the app, and a moment is too short for a server that is down. */
    @Test
    public void comingBackCutsALongPause() {
        for (int i = 0; i < 4; i++) {
            schedule.finished(TIMER, serverFailed(), 0);
        }
        assertEquals(50_000, schedule.delay(RESUME, 10_000));
        assertEquals(0, schedule.delay(RESUME, 60_000));
    }

    @Test
    public void aNewConnectionSyncsAtOnce() {
        schedule.finished(TIMER, empty(), 0);
        assertEquals(0, schedule.delay(CONNECTED, 1_000));
    }

    @Test
    public void goesOnWhenThereIsMore() {
        assertEquals(5_000, schedule.finished(TIMER, new Pass(Set.of(7L), true, null), 0));
        assertEquals(5_000, schedule.finished(DELETED, new Pass(Set.of(7L), true, null), 0));
    }

    private static Kind kind(boolean active, boolean running, boolean failed, boolean firstPassDone) {
        return AetherSyncStatus.of(active, running, failed, new AetherCache.SyncState("d1", "c1", 0, 500, firstPassDone)).kind;
    }

    @Test
    public void namesTheState() {
        assertEquals(Kind.STOPPED, kind(false, false, false, true));
        assertEquals(Kind.STOPPED, kind(false, true, true, false));
        assertEquals(Kind.FIRST, kind(true, true, false, false));
        assertEquals(Kind.SYNCING, kind(true, true, false, true));
        assertEquals(Kind.OFFLINE, kind(true, false, true, true));
        assertEquals(Kind.OFFLINE, kind(true, false, true, false));
        assertEquals(Kind.FRESH, kind(true, false, false, true));
        // Nothing has run yet, but it is about to
        assertEquals(Kind.FIRST, kind(true, false, false, false));
        assertEquals(500, AetherSyncStatus.of(true, false, false, new AetherCache.SyncState("d1", "c1", 0, 500, true)).lastSuccessAt);
    }

    /** The person has tapped "Try again" and sees that it is tried. */
    @Test
    public void tryingAgainIsNotAFailureYet() {
        assertEquals(Kind.SYNCING, kind(true, true, true, true));
        assertEquals(Kind.FIRST, kind(true, true, true, false));
    }
}
