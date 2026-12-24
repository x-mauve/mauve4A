package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static app.exteraless.aether.AetherRanges.OPEN;

import org.junit.Test;

import java.net.SocketTimeoutException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import app.exteraless.aether.AetherRanges.Range;

public class AetherChatWindowTest {

    private static final long ME = 1;
    private static final long PEER = 7;
    private static final long OTHER_PEER = 8;

    private static final class Source implements AetherChatWindow.Source {
        final List<String> asked = new ArrayList<>();
        private final Queue<AetherApi.Result<AetherApi.Window>> answers = new ArrayDeque<>();
        Runnable whileAsking = () -> {
        };

        Source answer(AetherApi.Result<AetherApi.Window> answer) {
            answers.add(answer);
            return this;
        }

        @Override
        public AetherApi.Result<AetherApi.Window> ask(long peer, int minId, int maxId) {
            assertEquals(PEER, peer);
            asked.add(minId + "-" + maxId);
            whileAsking.run();
            return answers.remove();
        }
    }

    private static final class Sink implements AetherChatWindow.Sink {
        final List<List<Integer>> shownIds = new ArrayList<>();

        @Override
        public void show(long peer, List<AetherMessage> messages) {
            assertEquals(PEER, peer);
            shownIds.add(messages.stream().map(message -> message.messageId).collect(Collectors.toList()));
        }
    }

    /** Answers like the server: from the oldest, 200 messages at most. */
    private static final class Archive implements AetherChatWindow.Source {
        private final List<AetherMessage> messages;
        int requests;

        Archive(List<AetherMessage> messages) {
            this.messages = messages;
        }

        @Override
        public AetherApi.Result<AetherApi.Window> ask(long peer, int minId, int maxId) {
            requests++;
            List<AetherMessage> found = messages.stream()
                    .filter(message -> message.messageId >= minId && message.messageId <= maxId)
                    .limit(201).collect(Collectors.toList());
            return found.size() <= 200 ? window(found, maxId, false)
                    : window(found.subList(0, 200), found.get(199).messageId, true);
        }
    }

    private final FakeCache cache = new FakeCache();
    private final AetherRemoved removed = new AetherRemoved(new FakeRemovedStore(), () -> 1000, Runnable::run);
    private final AetherChatWindow window = new AetherChatWindow(cache, removed);
    private final Source source = new Source();
    private final Sink sink = new Sink();

    private static AetherMessage message(int id) {
        AetherMessage message = new AetherMessage();
        message.peer = PEER;
        message.messageId = id;
        message.date = id * 10L;
        return message;
    }

    private static List<AetherMessage> ids(int from, int to) {
        return IntStream.rangeClosed(from, to).mapToObj(AetherChatWindowTest::message).collect(Collectors.toList());
    }

    private static List<Integer> numbers(int from, int to) {
        return IntStream.rangeClosed(from, to).boxed().collect(Collectors.toList());
    }

    /** Goes the whole way from the server's JSON, so that the test can't invent an answer the contract doesn't have. */
    private static AetherApi.Result<AetherApi.Window> window(List<AetherMessage> messages, int coveredMaxId, boolean truncated) {
        String json = messages.stream()
                .map(message -> "{\"peer\":" + message.peer + ",\"message_id\":" + message.messageId + ",\"date\":" + message.date + "}")
                .collect(Collectors.joining(","));
        return ask(new FakeAether().answer(200, "{\"ok\":true,\"data\":{\"messages\":[" + json + "],\"covered_max_id\":" + coveredMaxId
                + ",\"truncated\":" + truncated + "}}"));
    }

    private static AetherApi.Result<AetherApi.Window> noConnection() {
        return ask(new FakeAether().fail(new SocketTimeoutException()));
    }

    private static AetherApi.Result<AetherApi.Window> ask(FakeAether server) {
        return new AetherApi(server.http(() -> 1764633600L)).deleted(new AetherHttp.Signer("d1", FakeAether.privateKey()), PEER, 1, OPEN);
    }

    private AetherError load(int min, int max) {
        return window.load(ME, PEER, new Range(min, max), false, source, sink);
    }

    @Test
    public void showsTheCacheBeforeAsking() {
        cache.saveWindow(ME, PEER, new Range(10, 20), List.of(message(15)), 0);
        source.answer(window(List.of(message(25)), 30, false));
        source.whileAsking = () -> assertEquals(List.of(List.of(15)), sink.shownIds);
        assertNull(load(10, 30));
        assertEquals(List.of(List.of(15), List.of(25)), sink.shownIds);
        assertEquals(List.of("21-30"), source.asked);
        assertEquals(List.of(new Range(10, 30)), cache.covered(ME, PEER));
    }

    @Test
    public void doesNotAskTwice() {
        source.answer(window(List.of(message(15)), 20, false));
        load(10, 20);
        load(10, 20);
        assertEquals(List.of("10-20"), source.asked);
        assertEquals(List.of(List.of(15), List.of(15)), sink.shownIds);
    }

    @Test
    public void anEmptyAnswerCountsAsAsked() {
        source.answer(window(List.of(), OPEN, false));
        load(10, OPEN);
        load(10, OPEN);
        assertEquals(List.of("10-" + OPEN), source.asked);
        assertEquals(List.of(new Range(10, OPEN)), cache.covered(ME, PEER));
        assertEquals(List.of(), sink.shownIds);
    }

    @Test
    public void continuesACutAnswer() {
        source.answer(window(ids(1, 200), 200, true)).answer(window(ids(201, 250), 500, false));
        assertNull(load(1, 500));
        assertEquals(List.of("1-500", "201-500"), source.asked);
        assertEquals(List.of(new Range(1, 500)), cache.covered(ME, PEER));
        assertEquals(List.of(numbers(1, 200), numbers(201, 250)), sink.shownIds);
    }

    @Test
    public void fillsEveryHoleFromTheNewest() {
        cache.saveWindow(ME, PEER, new Range(10, 20), List.of(), 0);
        cache.saveWindow(ME, PEER, new Range(40, 50), List.of(), 0);
        source.answer(window(List.of(message(55)), 60, false))
                .answer(window(List.of(message(30)), 39, false))
                .answer(window(List.of(message(6)), 9, false));
        load(5, 60);
        assertEquals(List.of("51-60", "21-39", "5-9"), source.asked);
        assertEquals(List.of(new Range(5, 60)), cache.covered(ME, PEER));
    }

    @Test
    public void stopsAfterTenAnswersInARow() {
        for (int i = 1; i <= 11; i++) {
            source.answer(window(ids(i * 10 - 9, i * 10), i * 10, true));
        }
        assertNull(load(1, 5000));
        assertEquals(10, source.asked.size());
        assertEquals(List.of(new Range(1, 100)), cache.covered(ME, PEER));
    }

    @Test
    public void keepsWhatItGotWhenTheConnectionBreaks() {
        source.answer(window(ids(1, 200), 200, true)).answer(noConnection());
        assertEquals(AetherError.Kind.NETWORK, load(1, 500).kind);
        assertEquals(List.of(new Range(1, 200)), cache.covered(ME, PEER));
        assertEquals(200, cache.messages(ME, PEER, 1, 500).size());
        assertEquals(List.of(numbers(1, 200)), sink.shownIds);
    }

    /** Asking for the same range again and again would never end. */
    @Test
    public void anAnswerThatCoversNothingIsAnError() {
        source.answer(window(List.of(), 9, true));
        assertEquals(AetherError.Kind.SERVER, load(10, 20).kind);
        assertEquals(1, source.asked.size());
        assertEquals(List.of(), cache.covered(ME, PEER));
    }

    @Test
    public void anAnswerCoversNoMoreThanWasAsked() {
        source.answer(window(List.of(), 500, false));
        load(10, 20);
        assertEquals(List.of(new Range(10, 20)), cache.covered(ME, PEER));
    }

    @Test
    public void withoutASourceOnlyTheCacheIsShown() {
        cache.saveWindow(ME, PEER, new Range(10, 20), List.of(message(15)), 0);
        assertNull(window.load(ME, PEER, new Range(10, 30), false, null, sink));
        assertEquals(List.of(List.of(15)), sink.shownIds);
        assertEquals(List.of(new Range(10, 20)), cache.covered(ME, PEER));
    }

    @Test
    public void skipsRemovedMessages() {
        cache.saveWindow(ME, PEER, new Range(10, 20), ids(14, 15), 0);
        removed.remove(ME, PEER, List.of(15, 26));
        removed.removeDates(ME, PEER, 270, 270);
        source.answer(window(ids(25, 27), 30, false));
        load(10, 30);
        assertEquals(List.of(List.of(14), List.of(25)), sink.shownIds);
        assertEquals(5, cache.messages(ME, PEER, 10, 30).size());
    }

    /** The feed saves messages without covering a range, so the answer brings them again. */
    @Test
    public void showsAMessageOnce() {
        cache.saveWindow(ME, PEER, new Range(1, 1), ids(15, 16), 0);
        source.answer(window(ids(15, 17), 20, false));
        load(10, 20);
        assertEquals(List.of(List.of(15, 16), List.of(17)), sink.shownIds);
    }

    @Test
    public void showsTheLatestInAnEmptyChat() {
        cache.saveWindow(ME, PEER, new Range(1, 300), ids(1, 300), 0);
        source.answer(window(ids(301, 310), OPEN, false));
        source.whileAsking = () -> assertEquals(List.of(), sink.shownIds);
        assertNull(window.load(ME, PEER, new Range(1, OPEN), true, source, sink));
        assertEquals(List.of(numbers(111, 310)), sink.shownIds);
    }

    @Test
    public void anEmptyChatIsShownWithoutAConnectionToo() {
        cache.saveWindow(ME, PEER, new Range(1, 3), ids(1, 3), 0);
        source.answer(noConnection());
        assertNotNull(window.load(ME, PEER, new Range(1, OPEN), true, source, sink));
        assertEquals(List.of(List.of(1, 2, 3)), sink.shownIds);
    }

    /** The server answers from the oldest, so ten answers in a row would end years before the latest ones. */
    @Test
    public void findsTheLatestOfAHugeEmptyChat() {
        Archive archive = new Archive(ids(1, 10_000));
        assertNull(window.load(ME, PEER, new Range(1, OPEN), true, archive, sink));
        assertEquals(List.of(numbers(9801, 10_000)), sink.shownIds);
        assertTrue("asked " + archive.requests + " times", archive.requests <= 20);
        int before = archive.requests;
        window.load(ME, PEER, new Range(1, OPEN), true, archive, sink);
        assertEquals(before, archive.requests);
    }

    /** Ids are shared by all chats, so those of one chat come in clumps. */
    @Test
    public void findsTheLatestWhenTheyAreFarApart() {
        List<AetherMessage> messages = ids(1000, 1500);
        messages.addAll(ids(2_000_000, 2_000_450));
        messages.add(message(1_500_000_000));
        Archive archive = new Archive(messages);
        assertNull(window.load(ME, PEER, new Range(1, OPEN), true, archive, sink));
        List<Integer> expected = numbers(2_000_252, 2_000_450);
        expected.add(1_500_000_000);
        assertEquals(List.of(expected), sink.shownIds);
        assertTrue("asked " + archive.requests + " times", archive.requests <= 60);
    }

    @Test
    public void goesFurtherBackForWhatWasRemoved() {
        removed.remove(ME, PEER, numbers(2801, 3000));
        window.load(ME, PEER, new Range(1, OPEN), true, new Archive(ids(1, 3000)), sink);
        assertEquals(List.of(numbers(2601, 2800)), sink.shownIds);
    }

    @Test
    public void aGapFoundInAnEmptyChatEndsTheSearch() {
        source.answer(window(ids(1, 200), 200, true));
        source.whileAsking = () -> cache.setEpoch(ME, 1);
        assertNull(window.load(ME, PEER, new Range(1, OPEN), true, source, sink));
        assertEquals(1, source.asked.size());
        assertEquals(List.of(numbers(1, 200)), sink.shownIds);
    }

    /** Removing the newest ones must not empty the chat. */
    @Test
    public void removedMessagesTakeNoPlaceAmongTheLatest() {
        cache.saveWindow(ME, PEER, new Range(1, OPEN), ids(1, 600), 0);
        removed.remove(ME, PEER, numbers(301, 590));
        window.load(ME, PEER, new Range(1, OPEN), true, null, sink);
        List<Integer> expected = numbers(111, 300);
        expected.addAll(numbers(591, 600));
        assertEquals(List.of(expected), sink.shownIds);
    }

    @Test
    public void aNewEpochAsksAgain() {
        cache.saveWindow(ME, PEER, new Range(10, 20), List.of(message(15)), 0);
        cache.setEpoch(ME, 1);
        source.answer(window(List.of(message(15), message(16)), 20, false));
        load(10, 20);
        load(10, 20);
        assertEquals(List.of("10-20"), source.asked);
        assertEquals(List.of(new Range(10, 20)), cache.covered(ME, PEER));
    }

    @Test
    public void anAnswerFromAnOldEpochCoversNothing() {
        source.answer(window(List.of(message(15)), 20, false));
        source.whileAsking = () -> cache.setEpoch(ME, 1);
        load(10, 20);
        assertEquals(List.of(List.of(15)), sink.shownIds);
        assertEquals(1, cache.messages(ME, PEER, 10, 20).size());
        assertEquals(List.of(), cache.covered(ME, PEER));
    }

    @Test
    public void aFailedSaveIsShownButAskedAgain() {
        cache.failNext = true;
        source.answer(window(List.of(message(15)), 20, false));
        assertEquals(AetherError.Kind.SERVER, load(10, 20).kind);
        assertEquals(List.of(List.of(15)), sink.shownIds);
        assertEquals(List.of(), cache.covered(ME, PEER));
    }

    @Test
    public void aFailedReadIsAnErrorAndNotACrash() {
        cache.failReads = true;
        source.answer(window(List.of(message(15)), 20, false));
        assertEquals(AetherError.Kind.SERVER, load(10, 20).kind);
        assertEquals(AetherError.Kind.SERVER, window.load(ME, PEER, new Range(1, OPEN), true, source, sink).kind);
        assertEquals(AetherError.Kind.SERVER, window.load(ME, PEER, new Range(1, OPEN), true, null, sink).kind);
        assertEquals(List.of(), sink.shownIds);
    }

    /** The screen adds them on the UI thread. */
    @Test
    public void bringsManyMessagesInParts() {
        cache.saveWindow(ME, PEER, new Range(1, OPEN), ids(1, 450), 0);
        load(1, OPEN);
        assertEquals(List.of(numbers(1, 200), numbers(201, 400), numbers(401, 450)), sink.shownIds);
    }

    @Test
    public void chatsDoNotMix() {
        cache.saveWindow(ME, OTHER_PEER, new Range(10, 20), List.of(message(15)), 0);
        source.answer(window(List.of(), 20, false));
        load(10, 20);
        assertEquals(List.of("10-20"), source.asked);
        assertEquals(List.of(), sink.shownIds);
    }
}
