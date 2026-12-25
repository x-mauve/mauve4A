package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import app.exteraless.aether.AetherRemovedList.Imported;

public class AetherRemovedListTest {

    private static final long ME = 1;
    private static final long NINA = 7;
    private static final long OLEG = 8;

    private long now = 5000;
    private final FakeCache cache = new FakeCache();
    private final AetherRemoved removed = new AetherRemoved(new FakeRemovedStore(), () -> now, Runnable::run);

    private void cache(long peer, int... ids) {
        List<AetherMessage> messages = new ArrayList<>();
        for (int id : ids) {
            AetherMessage message = new AetherMessage();
            message.peer = peer;
            message.messageId = id;
            message.date = id * 100L;
            message.text = "text";
            messages.add(message);
        }
        cache.saveWindow(ME, peer, new AetherRanges.Range(1, 100), messages, 0);
    }

    private static String file(long userId, int version, String messages) {
        return "{\"schema_version\":" + version + ",\"user_id\":" + userId + ",\"messages\":[" + messages + "],\"ranges\":[]}";
    }

    private static String record(long peer, int id, boolean isRemoved, long changedAt) {
        return "{\"peer\":" + peer + ",\"id\":" + id + ",\"removed\":" + isRemoved + ",\"changed_at\":" + changedAt + "}";
    }

    private Imported merge(String text) {
        return AetherRemovedList.merge(removed, ME, ME, AetherRemovedList.parse(ME, text));
    }

    @Test
    public void hasTheNumbersOfTheScreen() {
        cache(NINA, 1, 2, 3);
        cache(OLEG, 1);
        removed.removeDates(ME, NINA, 0, 200);
        removed.remove(ME, OLEG, List.of(1));
        AetherRemovedList list = AetherRemovedList.of(cache, removed, ME, peer -> false);
        assertEquals(3, list.total);
        assertEquals(2, list.chats.size());
        assertEquals(NINA, list.chats.get(0).peer);
        assertEquals(2, list.chats.get(0).count);
    }

    /** The file has every record, so it is offered for the ones that the screen doesn't show too. */
    @Test
    public void knowsOfRecordsThatItDoesNotShow() {
        assertFalse(AetherRemovedList.of(cache, removed, ME, peer -> false).hasRecords);
        cache(NINA, 1);
        removed.remove(ME, NINA, List.of(1));
        AetherRemovedList hidden = AetherRemovedList.of(cache, removed, ME, peer -> peer == NINA);
        assertTrue(hidden.chats.isEmpty());
        assertEquals(0, hidden.total);
        assertTrue(hidden.hasRecords);
        removed.restoreAll(ME);
        assertTrue(AetherRemovedList.of(cache, removed, ME, peer -> false).hasRecords);
    }

    /** As on a full disk. Not the same as nothing removed. */
    @Test
    public void anUnreadableCacheIsNotAnEmptyList() {
        assertTrue(AetherRemovedList.of(cache, removed, ME, peer -> false).isCounted);
        removed.remove(ME, NINA, List.of(1));
        cache.failReads = true;
        AetherRemovedList list = AetherRemovedList.of(cache, removed, ME, peer -> false);
        assertFalse(list.isCounted);
        assertTrue(list.hasRecords);
    }

    @Test
    public void importsWhatIsNew() {
        Imported imported = merge(file(ME, 1, record(NINA, 1, true, 1000) + "," + record(OLEG, 2, true, 1000)));
        assertEquals(Imported.Kind.MERGED, imported.kind);
        assertEquals(2, imported.changes);
        assertEquals(Set.of(NINA, OLEG), imported.peers);
        assertTrue(removed.isRemoved(ME, NINA, 1, 100));
    }

    @Test
    public void saysWhenNothingIsNew() {
        String file = file(ME, 1, record(NINA, 1, true, 1000));
        merge(file);
        assertEquals(Imported.Kind.NOTHING_NEW, merge(file).kind);
        assertEquals(Imported.Kind.NOTHING_NEW, merge(file(ME, 1, "")).kind);
    }

    @Test
    public void saysWhyAFileIsRefused() {
        removed.remove(ME, NINA, List.of(1));
        String before = removed.export(ME);
        String record = record(NINA, 5, true, 1000);
        assertEquals(Imported.Kind.NOT_A_LIST, merge("\u0089PNG\r\n").kind);
        // Longer than a list may be
        assertEquals(Imported.Kind.NOT_A_LIST, merge(null).kind);
        assertEquals(Imported.Kind.ANOTHER_ACCOUNT, merge(file(2, 1, record)).kind);
        assertEquals(Imported.Kind.NEWER, merge(file(ME, 2, record)).kind);
        assertEquals(before, removed.export(ME));
    }

    /** The records would outlive the logout, which erases them. */
    @Test
    public void mergesNothingAfterALogout() {
        AetherRemovedFile.Parsed parsed = AetherRemovedList.parse(ME, file(ME, 1, record(NINA, 1, true, 1000)));
        assertEquals(Imported.Kind.UNREADABLE, AetherRemovedList.merge(removed, ME, 0, parsed).kind);
        assertFalse(removed.hasRecords(ME));
        assertEquals(Imported.Kind.MERGED, AetherRemovedList.merge(removed, ME, ME, parsed).kind);
    }

    @Test
    public void readsNoMoreThanAllowed() throws IOException {
        byte[] text = "{\"имя\":1}".getBytes(StandardCharsets.UTF_8);
        assertEquals("{\"имя\":1}", AetherRemovedList.readText(new ByteArrayInputStream(text), text.length));
        assertNull(AetherRemovedList.readText(new ByteArrayInputStream(text), text.length - 1));
        assertEquals("", AetherRemovedList.readText(new ByteArrayInputStream(new byte[0]), 10));
    }

    @Test
    public void theFileIsNamedByTheDay() {
        assertEquals("mauve-removed-messages-2026-01-05.json", AetherRemovedList.fileName(LocalDate.of(2026, 1, 5)));
    }
}
