package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static app.exteraless.aether.AetherSyncSchedule.Reason.CONNECTED;
import static app.exteraless.aether.AetherSyncSchedule.Reason.DELETED;
import static app.exteraless.aether.AetherSyncSchedule.Reason.NETWORK;
import static app.exteraless.aether.AetherSyncSchedule.Reason.RESUME;
import static app.exteraless.aether.AetherSyncSchedule.Reason.START;
import static app.exteraless.aether.AetherSyncSchedule.Reason.TAP;

import org.junit.Test;

import java.net.SocketTimeoutException;
import java.util.Set;

import app.exteraless.aether.AetherSync.Pass;

public class AetherSyncRunnerTest {

    private static final long REGULAR = 15 * 60_000;
    private static final long NONE = -1;

    private long now = 1_000_000;
    private long timerAt = NONE;
    private int started;

    private final AetherSyncRunner runner = new AetherSyncRunner(new AetherSyncRunner.Host() {
        @Override
        public long now() {
            return now;
        }

        @Override
        public void setTimer(long delay) {
            timerAt = now + delay;
        }

        @Override
        public void cancelTimer() {
            timerAt = NONE;
        }

        @Override
        public void startPass() {
            started++;
        }
    });

    private static Pass empty() {
        return new Pass(Set.of(), false, null);
    }

    private static Pass brought() {
        return new Pass(Set.of(7L), false, null);
    }

    private static Pass failed(FakeAether server) {
        AetherApi api = new AetherApi(server.http(() -> 1764633600L));
        return new Pass(Set.of(), false, api.sync(new AetherHttp.Signer("d1", FakeAether.privateKey()), null).error);
    }

    private static Pass noConnection() {
        return failed(new FakeAether().fail(new SocketTimeoutException()));
    }

    private static Pass rateLimited() {
        return failed(new FakeAether().answer(429, "{\"ok\":false,\"error\":{\"code\":\"rate_limited\",\"message\":\"\",\"retry_after\":2}}"));
    }

    private void pass(long millis) {
        now += millis;
        if (timerAt != NONE && timerAt <= now) {
            timerAt = NONE;
            runner.onTimer();
        }
    }

    private void assertNextIn(long delay) {
        assertEquals(delay, timerAt - now);
    }

    @Test
    public void runsOnePassAtATime() {
        runner.request(CONNECTED);
        assertEquals(1, started);
        assertTrue(runner.isBusy());
        runner.request(CONNECTED);
        runner.request(RESUME);
        assertEquals(1, started);
        runner.onFinished(empty());
        // Whoever asked during the pass may need what came after it
        assertEquals(2, started);
        runner.onFinished(empty());
        assertEquals(2, started);
        assertFalse(runner.isBusy());
        assertNextIn(REGULAR);
    }

    @Test
    public void openingTheAppIsOnePass() {
        runner.request(RESUME);
        runner.request(START);
        runner.onFinished(empty());
        runner.request(START);
        assertEquals(1, started);
        assertNextIn(REGULAR);
    }

    @Test
    public void aTapDuringAPassIsAnsweredByIt() {
        runner.request(RESUME);
        runner.request(TAP);
        runner.onFinished(empty());
        assertEquals(1, started);
    }

    @Test
    public void theTimerGoesOn() {
        runner.request(RESUME);
        runner.onFinished(empty());
        pass(REGULAR);
        assertEquals(2, started);
        runner.onFinished(empty());
        assertNextIn(REGULAR);
    }

    @Test
    public void aDeletionComesBeforeTheTimer() {
        runner.request(RESUME);
        runner.onFinished(empty());
        pass(60_000);
        runner.request(DELETED);
        assertNextIn(3_000);
        pass(3_000);
        assertEquals(2, started);
        runner.onFinished(empty());
        assertNextIn(15_000);
        pass(15_000);
        runner.onFinished(empty());
        assertNextIn(REGULAR);
    }

    @Test
    public void manyDeletionsAreOnePass() {
        runner.request(DELETED);
        pass(1_000);
        runner.request(DELETED);
        assertNextIn(2_000);
        pass(2_000);
        assertEquals(1, started);
    }

    /** The first pass can't have the last deletion of a row: the server had no time to write it down. */
    @Test
    public void theLastDeletionOfARowGetsAPassOfItsOwn() {
        runner.request(DELETED);
        pass(2_900);
        runner.request(DELETED);
        pass(100);
        assertEquals(1, started);
        runner.onFinished(brought());
        assertNextIn(3_000);
        pass(3_000);
        assertEquals(2, started);
        runner.onFinished(brought());
        assertNextIn(REGULAR);
    }

    /** Timers go by another clock than the one of the host, and the two round differently. */
    @Test
    public void aTimerThatIsAMillisecondEarlyIsInTime() {
        runner.request(DELETED);
        now += 2_999;
        runner.onTimer();
        runner.onFinished(brought());
        assertNextIn(REGULAR);
    }

    @Test
    public void aDeletionDuringAPassGetsTheNextOne() {
        runner.request(RESUME);
        runner.request(DELETED);
        runner.onFinished(empty());
        assertNextIn(3_000);
        pass(3_000);
        assertEquals(2, started);
        runner.onFinished(empty());
        assertNextIn(15_000);
    }

    @Test
    public void theNetworkThatCameBackDuringAPassHelps() {
        runner.request(RESUME);
        runner.request(NETWORK);
        runner.onFinished(noConnection());
        assertEquals(2, started);
        runner.onFinished(empty());
        assertEquals(2, started);
    }

    @Test
    public void tellsAFailure() {
        runner.request(RESUME);
        runner.onFinished(noConnection());
        assertTrue(runner.isFailed());
        assertFalse(runner.isBusy());
        assertNextIn(30_000);
        runner.request(TAP);
        assertTrue(runner.isBusy());
        runner.onFinished(empty());
        assertFalse(runner.isFailed());

    }

    /** The connection is fine, the feed is just long. */
    @Test
    public void isBusyBetweenThePartsOfALongFeed() {
        runner.request(CONNECTED);
        runner.onFinished(new Pass(Set.of(7L), true, null));
        assertTrue(runner.isBusy());
        assertNextIn(5_000);
        pass(5_000);
        runner.onFinished(rateLimited());
        assertTrue(runner.isBusy());
        assertFalse(runner.isFailed());
        assertNextIn(2_000);
        pass(2_000);
        runner.onFinished(brought());
        assertFalse(runner.isBusy());
        assertEquals(3, started);
    }

    private static Pass rateLimited(String retryAfter) {
        return failed(new FakeAether().answer(429, "{\"ok\":false,\"error\":{\"code\":\"rate_limited\",\"message\":\"\"" + retryAfter + "}}"));
    }

    /** Nobody should look at a spinner for an hour. */
    @Test
    public void aLongWaitIsAFailure() {
        runner.request(CONNECTED);
        runner.onFinished(rateLimited(",\"retry_after\":3600"));
        assertFalse(runner.isBusy());
        assertTrue(runner.isFailed());
        assertNextIn(3_600_000);
    }

    @Test
    public void aLimitWithoutATimeIsAFailure() {
        runner.request(CONNECTED);
        runner.onFinished(rateLimited(""));
        assertFalse(runner.isBusy());
        assertTrue(runner.isFailed());
        assertNextIn(30_000);
    }

    /** Timers stand still while the phone sleeps. */
    @Test
    public void catchesUpAfterASleep() {
        runner.request(RESUME);
        runner.onFinished(empty());
        now += REGULAR - 1;
        runner.wake();
        assertEquals(1, started);
        now += 1;
        runner.wake();
        assertEquals(2, started);
        runner.wake();
        assertEquals(2, started);
    }

    /** The phone sleeps past the timer, and Telegram reports a deletion before the timer wakes up. */
    @Test
    public void aStalledTimerDoesNotHoldADeletion() {
        runner.request(RESUME);
        runner.onFinished(empty());
        now += REGULAR + 60_000;
        runner.request(DELETED);
        assertNextIn(3_000);
    }

    /** Telegram says that it is connected after everything it catches up with. The server of Aether may still be down. */
    @Test
    public void telegramAloneDoesNotCutThePause() {
        runner.request(RESUME);
        for (int i = 0; i < 4; i++) {
            runner.onFinished(noConnection());
            runner.onConnected(false, false);
            assertEquals(i + 1, started);
            if (i < 3) {
                pass(timerAt - now);
            }
        }
        assertNextIn(3_600_000);
        // It may have been the uplink of a router, but not more often than once a minute
        now += 10_000;
        runner.onConnected(false, true);
        assertEquals(4, started);
        assertNextIn(50_000);
    }

    @Test
    public void theNetworkThatIsBackCutsThePause() {
        runner.request(RESUME);
        runner.onFinished(noConnection());
        now += 1_000;
        runner.onConnected(true, true);
        assertEquals(2, started);
    }

    @Test
    public void connectingAnewIsNoReasonToAsk() {
        runner.request(RESUME);
        runner.onFinished(empty());
        now += 5 * 60_000;
        runner.onConnected(false, true);
        assertEquals(1, started);
        now += REGULAR;
        runner.onConnected(false, false);
        assertEquals(2, started);
    }

    @Test
    public void stopsForGood() {
        runner.request(RESUME);
        runner.stop();
        runner.onFinished(empty());
        assertEquals(NONE, timerAt);
        runner.request(CONNECTED);
        runner.wake();
        assertEquals(1, started);
        assertFalse(runner.isBusy());
    }
}
