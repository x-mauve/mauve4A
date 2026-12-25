package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.net.SocketTimeoutException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import app.exteraless.aether.AetherRanges.Range;
import app.exteraless.aether.AetherSync.Pass;

public class AetherSyncTest {

    private static final long ME = 1;

    private static final class Source implements AetherSync.Source {
        final List<String> cursors = new ArrayList<>();
        private final Queue<AetherApi.Result<AetherApi.Feed>> answers = new ArrayDeque<>();
        /** Gets the number of the request. */
        Consumer<Integer> whileAsking = request -> {
        };

        Source answer(AetherApi.Result<AetherApi.Feed> answer) {
            answers.add(answer);
            return this;
        }

        @Override
        public AetherApi.Result<AetherApi.Feed> page(String cursor) {
            cursors.add(cursor);
            whileAsking.accept(cursors.size());
            return answers.remove();
        }
    }

    private final FakeCache cache = new FakeCache();
    private final Source source = new Source();
    private long now = 1000;
    private long elapsed;
    private final AetherSync sync = new AetherSync(cache, () -> now, () -> elapsed);

    private static AetherMessage message(long peer, int id) {
        AetherMessage message = new AetherMessage();
        message.peer = peer;
        message.messageId = id;
        message.date = id * 10L;
        message.text = "text";
        return message;
    }

    /** From the server's JSON on, so that the test can't invent an answer the contract doesn't have. */
    private static AetherApi.Result<AetherApi.Feed> feed(List<AetherMessage> messages, String cursor, boolean hasMore, long since) {
        String events = messages.stream()
                .map(message -> "{\"type\":\"deleted\",\"message\":{\"peer\":" + message.peer + ",\"message_id\":" + message.messageId
                        + ",\"date\":" + message.date + ",\"text\":\"" + message.text + "\"}}")
                .collect(Collectors.joining(","));
        return ask(new FakeAether().answer(200, "{\"ok\":true,\"data\":{\"events\":[" + events + "],\"cursor\":\"" + cursor
                + "\",\"has_more\":" + hasMore + (since != 0 ? ",\"since\":" + since : "") + "}}"));
    }

    private static AetherApi.Result<AetherApi.Feed> refused() {
        return ask(new FakeAether().answer(400, "{\"ok\":false,\"error\":{\"code\":\"bad_request\",\"message\":\"\"}}"));
    }

    private static AetherApi.Result<AetherApi.Feed> noConnection() {
        return ask(new FakeAether().fail(new SocketTimeoutException()));
    }

    private static AetherApi.Result<AetherApi.Feed> ask(FakeAether server) {
        return new AetherApi(server.http(() -> 1764633600L)).sync(new AetherHttp.Signer("d1", FakeAether.privateKey()), null);
    }

    private Pass run() {
        return sync.run(ME, "d1", source);
    }

    /** An earlier pass that went well. */
    private void synced(String deviceId, String cursor, long at) {
        cache.saveFeed(ME, List.of(), new AetherCache.SyncState(deviceId, cursor, 0, at, true));
    }

    @Test
    public void startsWithoutACursorAndGoesOn() {
        source.answer(feed(List.of(message(7, 1)), "c1", true, 500)).answer(feed(List.of(message(8, 2)), "c2", false, 0));
        Pass pass = run();
        assertEquals(Arrays.asList(null, "c1"), source.cursors);
        assertEquals(Set.of(7L, 8L), pass.peers);
        assertFalse(pass.more);
        assertNull(pass.error);
        assertEquals("c2", cache.syncState(ME).cursor);
        assertEquals("d1", cache.syncState(ME).deviceId);
        assertTrue(cache.syncState(ME).firstPassDone);
        assertEquals("text", cache.message(ME, 7, 1).text);
        assertEquals("text", cache.message(ME, 8, 2).text);
    }

    @Test
    public void continuesFromTheSavedCursor() {
        synced("d1", "c5", 900);
        source.answer(feed(List.of(), "c6", false, 0));
        Pass pass = run();
        assertEquals(List.of("c5"), source.cursors);
        assertEquals(Set.of(), pass.peers);
        assertEquals("c6", cache.syncState(ME).cursor);
    }

    @Test
    public void aFailedSaveDoesNotMoveTheCursor() {
        synced("d1", "c5", 900);
        cache.failNext = true;
        source.answer(feed(List.of(message(7, 1)), "c6", false, 0));
        Pass pass = run();
        assertEquals(AetherError.Kind.SERVER, pass.error.kind);
        assertEquals(Set.of(), pass.peers);
        assertEquals("c5", cache.syncState(ME).cursor);
        assertEquals(900, cache.syncState(ME).lastSuccessAt);
        assertNull(cache.message(ME, 7, 1));
    }

    @Test
    public void anUnreadableCacheAsksNothing() {
        cache.failReads = true;
        assertEquals(AetherError.Kind.SERVER, run().error.kind);
        assertEquals(List.of(), source.cursors);
    }

    @Test
    public void keepsWhatCameBeforeAnError() {
        source.answer(feed(List.of(message(7, 1)), "c1", true, 500)).answer(noConnection());
        Pass pass = run();
        assertEquals(AetherError.Kind.NETWORK, pass.error.kind);
        assertEquals(Set.of(7L), pass.peers);
        assertEquals("c1", cache.syncState(ME).cursor);
        assertEquals(0, cache.syncState(ME).lastSuccessAt);
        assertFalse(cache.syncState(ME).firstPassDone);
        assertEquals("text", cache.message(ME, 7, 1).text);
    }

    @Test
    public void stopsAfterTwentyPages() {
        for (int i = 1; i <= AetherSync.MAX_PAGES + 1; i++) {
            source.answer(feed(List.of(message(7, i)), "c" + i, true, 0));
        }
        Pass pass = run();
        assertTrue(pass.more);
        assertNull(pass.error);
        assertEquals(20, source.cursors.size());
        assertEquals("c20", cache.syncState(ME).cursor);
        assertEquals(0, cache.syncState(ME).lastSuccessAt);
        assertFalse(cache.syncState(ME).firstPassDone);
    }

    @Test
    public void anotherDeviceStartsOver() {
        synced("d1", "c5", 900);
        source.answer(feed(List.of(), "e1", true, 800)).answer(noConnection());
        sync.run(ME, "d2", source);
        assertEquals(Arrays.asList(null, "e1"), source.cursors);
        assertEquals("d2", cache.syncState(ME).deviceId);
        // The gap is measured from it, whoever synced then
        assertEquals(900, cache.syncState(ME).lastSuccessAt);
        assertFalse(cache.syncState(ME).firstPassDone);
    }

    @Test
    public void restartsWhenTheCursorIsRefused() {
        synced("d1", "old", 900);
        source.answer(refused()).answer(feed(List.of(message(7, 1)), "c1", false, 800));
        Pass pass = run();
        assertEquals(Arrays.asList("old", null), source.cursors);
        assertNull(pass.error);
        assertEquals("c1", cache.syncState(ME).cursor);
        assertTrue(cache.syncState(ME).firstPassDone);
    }

    @Test
    public void doesNotRestartTwice() {
        source.answer(refused()).answer(refused());
        assertEquals(AetherError.Kind.BAD_REQUEST, run().error.kind);
        assertEquals(1, source.cursors.size());

        synced("d1", "old", 900);
        source.cursors.clear();
        source.answers.clear();
        source.answer(refused()).answer(refused()).answer(refused());
        assertEquals(AetherError.Kind.BAD_REQUEST, run().error.kind);
        assertEquals(2, source.cursors.size());
    }

    @Test
    public void doesNotGoInCircles() {
        synced("d1", "old", 900);
        source.answer(refused()).answer(feed(List.of(), "c1", true, 800)).answer(refused());
        assertEquals(AetherError.Kind.BAD_REQUEST, run().error.kind);
        assertEquals(Arrays.asList("old", null, "c1"), source.cursors);
    }

    @Test
    public void remembersWhenTheLastPageWasAskedFor() {
        source.answer(feed(List.of(), "c1", true, 500)).answer(feed(List.of(), "c2", false, 0));
        source.whileAsking = request -> pass(100);
        run();
        assertEquals(1100, cache.syncState(ME).lastSuccessAt);
    }

    private void pass(int seconds) {
        now += seconds;
        elapsed += seconds * 1000L;
    }

    /** The first request of the app may find out that the clock of the phone is wrong. */
    @Test
    public void goesByTheClockThatTheRequestHasCorrected() {
        source.answer(feed(List.of(), "c1", false, 500));
        source.whileAsking = request -> {
            now += 86_400;
            pass(2);
        };
        run();
        assertEquals(87_400, cache.syncState(ME).lastSuccessAt);
    }

    private void restartAt(long since) {
        synced("d1", "old", 10_000);
        cache.saveWindow(ME, 7, new Range(1, 100), List.of(message(7, 50)), 0);
        source.answer(refused()).answer(feed(List.of(), "c1", false, since));
        run();
    }

    @Test
    public void noGapKeepsTheRanges() {
        restartAt(9_000);
        assertEquals(0, cache.epoch(ME));
        assertEquals(List.of(new Range(1, 100)), cache.covered(ME, 7));
    }

    @Test
    public void aGapMakesEveryRangeUnasked() {
        restartAt(20_000);
        assertEquals(1, cache.epoch(ME));
        assertEquals(List.of(), cache.covered(ME, 7));
        assertEquals("text", cache.message(ME, 7, 50).text);
    }

    @Test
    public void aSmallClockErrorIsNotAGap() {
        restartAt(10_200);
        assertEquals(0, cache.epoch(ME));
    }

    @Test
    public void theFirstFeedEverIsNotAGap() {
        source.answer(feed(List.of(), "c1", false, 20_000));
        run();
        assertEquals(0, cache.epoch(ME));
    }

    @Test
    public void clearingStartsOver() {
        synced("d1", "c5", 900);
        cache.setEpoch(ME, 3);
        cache.saveWindow(ME, 7, new Range(1, 100), List.of(message(7, 50)), 3);
        cache.clear(ME);
        assertEquals(0, cache.count(ME));
        assertFalse(cache.syncState(ME).firstPassDone);
        assertEquals(List.of(new Range(1, 100)), AetherRanges.holes(cache.covered(ME, 7), 1, 100));
        // A request that began before the clearing still belongs to this epoch
        assertEquals(3, cache.epoch(ME));
        source.answer(feed(List.of(message(7, 50)), "c1", false, 500));
        run();
        assertEquals(Arrays.asList((String) null), source.cursors);
        assertTrue(cache.syncState(ME).firstPassDone);
        assertEquals(3, cache.epoch(ME));
    }

    /** The open chat gets what is new, but not thousands at once. */
    @Test
    public void handsOutTheLatestOfAChat() {
        source.answer(feed(List.of(message(7, 5), message(8, 9), message(7, 3)), "c1", true, 500))
                .answer(feed(List.of(message(7, 4), message(7, 5)), "c2", false, 0));
        Pass pass = run();
        assertEquals(List.of(3, 4, 5), ids(pass.latest(7, 10)));
        assertEquals(List.of(4, 5), ids(pass.latest(7, 2)));
        assertEquals(List.of(9), ids(pass.latest(8, 10)));
        assertEquals(List.of(), ids(pass.latest(9, 10)));
    }

    private static List<Integer> ids(List<AetherMessage> messages) {
        return messages.stream().map(message -> message.messageId).collect(Collectors.toList());
    }

    @Test
    public void accountsDoNotMix() {
        synced("d1", "c5", 900);
        source.answer(feed(List.of(message(7, 1)), "x1", false, 0));
        sync.run(2, "d1", source);
        assertEquals(Arrays.asList((String) null), source.cursors);
        assertEquals("c5", cache.syncState(ME).cursor);
        assertEquals(0, cache.count(ME));
        assertEquals(1, cache.count(2));
    }
}
