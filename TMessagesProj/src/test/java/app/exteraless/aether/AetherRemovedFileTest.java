package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonParser;

import org.junit.Test;

import java.util.List;

import app.exteraless.aether.AetherRemoved.Message;
import app.exteraless.aether.AetherRemoved.Range;
import app.exteraless.aether.AetherRemovedFile.Parsed;
import app.exteraless.aether.AetherRemovedFile.Problem;

public class AetherRemovedFileTest {

    private static final long ME = 1;
    private static final long PEER = 2;
    /** As in the spec. */
    private static final String EXAMPLE = "{\"schema_version\": 1, \"user_id\": 1,"
            + "\"messages\": [{\"peer\": 2, \"id\": 4521, \"removed\": true, \"changed_at\": 1798040000}],"
            + "\"ranges\": [{\"peer\": 2, \"from\": 0, \"to\": 1798040000, \"removed\": true, \"changed_at\": 1798040000}]}";

    private long now = 1000;
    private final FakeRemovedStore store = new FakeRemovedStore();
    private final AetherRemoved removed = new AetherRemoved(store, () -> now, Runnable::run);

    private static String file(String messages, String ranges) {
        return "{\"schema_version\":1,\"user_id\":1,\"messages\":[" + messages + "],\"ranges\":[" + ranges + "]}";
    }

    private static String message(int id, boolean isRemoved, long changedAt) {
        return "{\"peer\":2,\"id\":" + id + ",\"removed\":" + isRemoved + ",\"changed_at\":" + changedAt + "}";
    }

    private static String range(int from, int to, boolean isRemoved, long changedAt) {
        return "{\"peer\":2,\"from\":" + from + ",\"to\":" + to + ",\"removed\":" + isRemoved + ",\"changed_at\":" + changedAt + "}";
    }

    private static Parsed readable(String json) {
        Parsed parsed = AetherRemovedFile.read(ME, json);
        assertEquals(Problem.NONE, parsed.problem);
        return parsed;
    }

    private static void assertProblem(Problem problem, String json) {
        Parsed parsed = AetherRemovedFile.read(ME, json);
        assertEquals(json, problem, parsed.problem);
        assertTrue(parsed.messages.isEmpty());
        assertTrue(parsed.ranges.isEmpty());
    }

    private int merge(String json) {
        return removed.merge(ME, readable(json));
    }

    @Test
    public void writesTheFormatOfTheSpec() {
        String json = AetherRemovedFile.write(ME, List.of(new Message(PEER, 4521, true, 1798040000L)),
                List.of(new Range(PEER, 0, 1798040000, true, 1798040000L)));
        assertEquals(JsonParser.parseString(EXAMPLE), JsonParser.parseString(json));
    }

    @Test
    public void readsItsOwnFile() {
        String json = AetherRemovedFile.write(ME,
                List.of(new Message(1234567890123L, 5, false, 1000), new Message(PEER, Integer.MAX_VALUE, true, 2000)),
                List.of(new Range(PEER, 10, Integer.MAX_VALUE, false, 3000)));
        Parsed parsed = readable(json);
        assertEquals(2, parsed.messages.size());
        assertEquals(1234567890123L, parsed.messages.get(0).peer);
        assertEquals(5, parsed.messages.get(0).id);
        assertFalse(parsed.messages.get(0).removed);
        assertEquals(1000, parsed.messages.get(0).changedAt);
        assertEquals(Integer.MAX_VALUE, parsed.messages.get(1).id);
        assertTrue(parsed.messages.get(1).removed);
        assertEquals(1, parsed.ranges.size());
        assertEquals(PEER, parsed.ranges.get(0).peer);
        assertEquals(10, parsed.ranges.get(0).from);
        assertEquals(Integer.MAX_VALUE, parsed.ranges.get(0).to);
        assertFalse(parsed.ranges.get(0).removed);
        assertEquals(3000, parsed.ranges.get(0).changedAt);
        assertTrue(readable(AetherRemovedFile.write(ME, List.of(), List.of())).messages.isEmpty());
    }

    @Test
    public void refusesWhatItCannotRead() {
        for (String json : new String[]{"", " ", "<html>", "[]", "{}", "null", "1", "\"text\"", "{\"schema_version\":1", "\u0089PNG\r\n\u001a\n",
                "{\"user_id\":1,\"messages\":[],\"ranges\":[]}",
                "{\"schema_version\":\"1\",\"user_id\":1}", "{\"schema_version\":0,\"user_id\":1}", "{\"schema_version\":1.5,\"user_id\":1}",
                "{\"schema_version\":1}", "{\"schema_version\":1,\"user_id\":\"1\"}",
                "{\"schema_version\":1,\"user_id\":1,\"messages\":{},\"ranges\":[]}",
                "{\"schema_version\":1,\"user_id\":1,\"messages\":[],\"ranges\":5}"}) {
            assertProblem(Problem.NOT_A_LIST, json);
        }
    }

    @Test
    public void refusesAnotherAccount() {
        assertProblem(Problem.ANOTHER_ACCOUNT, EXAMPLE.replace("\"user_id\": 1", "\"user_id\": 3"));
    }

    @Test
    public void refusesANewerFormat() {
        assertProblem(Problem.NEWER, "{\"schema_version\":2,\"user_id\":1}");
        assertProblem(Problem.NEWER, "{\"schema_version\":2,\"user_id\":3}");
        assertProblem(Problem.NEWER, "{\"schema_version\":2,\"list\":[]}");
    }

    @Test
    public void skipsBrokenRecords() {
        Parsed parsed = readable(file("5,null,{},[],{\"id\":5,\"removed\":true,\"changed_at\":1000},"
                        + message(-5, true, 1000) + "," + message(0, true, 1000) + "," + message(6, true, 0) + ","
                        + "{\"peer\":2,\"id\":7,\"changed_at\":1000},"
                        + "{\"peer\":2,\"id\":7,\"removed\":1,\"changed_at\":1000},"
                        + "{\"peer\":2,\"id\":7.5,\"removed\":true,\"changed_at\":1000},"
                        + "{\"peer\":2,\"id\":4294967303,\"removed\":true,\"changed_at\":1000},"
                        + "{\"peer\":2,\"id\":8,\"removed\":true,\"changed_at\":1e99},"
                        + message(9, true, 1000),
                range(-1, 5, true, 1000) + "," + range(6, 5, true, 1000) + "," + "{\"peer\":2,\"from\":0,\"removed\":true,\"changed_at\":1000},"
                        + range(5, 5, true, 1000)));
        assertEquals(1, parsed.messages.size());
        assertEquals(9, parsed.messages.get(0).id);
        assertEquals(1, parsed.ranges.size());
        assertEquals(5, parsed.ranges.get(0).from);
    }

    @Test
    public void theLaterChangeWins() {
        removed.remove(ME, PEER, List.of(5));
        now = 2000;
        removed.restore(ME, PEER);
        assertEquals(1, merge(file(message(5, true, 1000) + "," + message(6, true, 1000), "")));
        assertFalse(removed.isRemoved(ME, PEER, 5, 100));
        assertTrue(removed.isRemoved(ME, PEER, 6, 100));
        assertEquals(1, merge(file(message(5, true, 3000), "")));
        assertTrue(removed.isRemoved(ME, PEER, 5, 100));
    }

    @Test
    public void theLaterChangeWinsForDatesToo() {
        removed.removeDates(ME, PEER, 0, 500);
        now = 2000;
        removed.restore(ME, PEER);
        assertEquals(1, merge(file("", range(0, 500, true, 1000) + "," + range(600, 700, true, 1000))));
        assertFalse(removed.isRemoved(ME, PEER, 5, 100));
        assertTrue(removed.isRemoved(ME, PEER, 5, 650));
        assertEquals(1, merge(file("", range(0, 500, true, 3000))));
        assertTrue(removed.isRemoved(ME, PEER, 5, 100));
    }

    /** Each phone clears a chat at its own moment, so the dates in the two lists hardly ever match. */
    @Test
    public void anOldRemovalWithOtherDatesDoesNotHideWhatWasRestored() {
        removed.removeDates(ME, PEER, 0, 1500);
        now = 2000;
        removed.restore(ME, PEER);
        assertEquals(1, merge(file("", range(0, 1200, true, 1200))));
        assertFalse(removed.isRemoved(ME, PEER, 5, 100));
        merge(file("", range(0, 1200, true, 3000)));
        assertTrue(removed.isRemoved(ME, PEER, 5, 100));
        assertFalse(removed.isRemoved(ME, PEER, 6, 1300));
    }

    @Test
    public void anOldRemovalOfAMessageDoesNotHideItInRestoredDates() {
        removed.removeDates(ME, PEER, 0, 500);
        now = 2000;
        removed.restore(ME, PEER);
        merge(file(message(5, true, 1000) + "," + message(6, true, 1000), ""));
        assertFalse(removed.isRemoved(ME, PEER, 5, 100));
        assertTrue(removed.isRemoved(ME, PEER, 6, 600));
    }

    @Test
    public void datesRestoredElsewhereShowAMessageRemovedHereBefore() {
        removed.remove(ME, PEER, List.of(5));
        merge(file("", range(0, 500, false, 3000)));
        assertFalse(removed.isRemoved(ME, PEER, 5, 100));
    }

    /** No phone may hide what another one shows, whatever the order of the records. */
    @Test
    public void ofChangesInOneSecondTheRestoringOneWins() {
        merge(file(message(5, true, 1000) + "," + message(6, false, 1000), range(0, 500, false, 1000) + "," + range(0, 600, true, 1000)));
        assertFalse(removed.isRemoved(ME, PEER, 5, 100));
        assertFalse(removed.isRemoved(ME, PEER, 6, 550));
        assertTrue(removed.isRemoved(ME, PEER, 7, 550));
        assertEquals(1, merge(file(message(5, false, 1000) + "," + message(6, true, 1000), "")));
    }

    @Test
    public void aRemovalHereIsLaterThanAnyMergedChange() {
        merge(file("", range(0, 5000, false, 9000)));
        removed.remove(ME, PEER, List.of(5));
        assertTrue(removed.isRemoved(ME, PEER, 5, 100));
        assertFalse(removed.isRemoved(ME, PEER, 6, 100));
        merge(file(message(6, false, 9500), ""));
        removed.removeDates(ME, PEER, 0, 500);
        assertTrue(removed.isRemoved(ME, PEER, 6, 100));
    }

    @Test
    public void restoringHereIsLaterThanAnyMergedChange() {
        merge(file(message(5, true, 1000), range(0, 500, true, 9000)));
        removed.restore(ME, PEER);
        assertEquals(0, merge(file(message(5, true, 9000), "")));
        assertFalse(removed.isRemoved(ME, PEER, 5, 100));
    }

    @Test
    public void mergingTwiceChangesNothing() {
        String json = file(message(5, true, 1000) + "," + message(6, false, 1000), range(0, 500, true, 1000));
        assertEquals(3, merge(json));
        assertEquals(0, merge(json));
        assertEquals(0, merge(removed.export(ME)));
    }

    @Test
    public void mergedRecordsAreSaved() {
        merge(file(message(5, true, 1000), range(600, 700, true, 1000)));
        AetherRemoved reopened = new AetherRemoved(store, () -> now, Runnable::run);
        assertTrue(reopened.isRemoved(ME, PEER, 5, 100));
        assertTrue(reopened.isRemoved(ME, PEER, 6, 650));
    }

    /** The clock of the other phone may be ahead. */
    @Test
    public void whatWasRestoredHereStaysRestored() {
        String json = file(message(5, true, 9000), range(0, 500, true, 9000));
        merge(json);
        removed.restore(ME, PEER);
        assertEquals(0, merge(json));
        assertFalse(removed.isRemoved(ME, PEER, 5, 100));
        removed.remove(ME, PEER, List.of(5));
        removed.removeDates(ME, PEER, 0, 500);
        assertEquals(0, merge(file(message(5, false, 9000), range(0, 500, false, 9000))));
        assertTrue(removed.isRemoved(ME, PEER, 5, 1000));
        assertTrue(removed.isRemoved(ME, PEER, 6, 100));
    }

    @Test
    public void restoredRecordsTravelToo() {
        removed.remove(ME, PEER, List.of(5));
        removed.removeDates(ME, PEER, 0, 500);
        AetherRemoved other = new AetherRemoved(new FakeRemovedStore(), () -> now, Runnable::run);
        other.merge(ME, readable(removed.export(ME)));
        assertTrue(other.isRemoved(ME, PEER, 5, 1000));
        assertTrue(other.isRemoved(ME, PEER, 6, 100));
        now = 2000;
        removed.restoreAll(ME);
        assertEquals(2, other.merge(ME, readable(removed.export(ME))));
        assertFalse(other.isRemoved(ME, PEER, 5, 1000));
        assertFalse(other.isRemoved(ME, PEER, 6, 100));
    }

    @Test
    public void aRefusedFileChangesNothing() {
        assertEquals(0, removed.merge(ME, AetherRemovedFile.read(ME, "<html>")));
        assertEquals("[]", JsonParser.parseString(removed.export(ME)).getAsJsonObject().get("messages").toString());
    }
}
