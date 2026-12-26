package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongPredicate;

public class AetherRemovedChatsTest {

    private static final long ME = 1;
    private static final long OTHER_ME = 2;
    private static final long NINA = 7;
    private static final long OLEG = 8;

    private final FakeCache cache = new FakeCache();
    private final AetherRemoved removed = new AetherRemoved(new FakeRemovedStore(), () -> 5000L, Runnable::run);

    /** A message for every id, its date is the id times 100. */
    private void cache(long userId, long peer, int... ids) {
        List<AetherMessage> messages = new ArrayList<>();
        for (int id : ids) {
            AetherMessage message = new AetherMessage();
            message.peer = peer;
            message.messageId = id;
            message.date = id * 100L;
            message.text = "text";
            messages.add(message);
        }
        cache.saveWindow(userId, peer, new AetherRanges.Range(1, 100), messages, 0);
    }

    private String list(long userId, LongPredicate isHidden) {
        StringBuilder result = new StringBuilder();
        for (AetherRemovedChats.Chat chat : AetherRemovedChats.list(cache, removed, userId, isHidden)) {
            result.append(chat.peer).append(':').append(chat.count).append(' ');
        }
        return result.toString().trim();
    }

    @Test
    public void countsWhatThisPhoneKnows() {
        cache(ME, NINA, 1, 2, 3, 4);
        cache(ME, OLEG, 1, 2);
        cache(OTHER_ME, OLEG, 1, 2, 3);
        assertEquals("", list(ME, peer -> false));
        // 9 isn't in the cache
        removed.remove(ME, NINA, List.of(1, 9));
        assertEquals("7:1", list(ME, peer -> false));
        // 1 is removed by its number and by both ranges
        removed.removeDates(ME, NINA, 0, 200);
        removed.removeDates(ME, NINA, 100, 300);
        removed.remove(ME, OLEG, List.of(2));
        assertEquals("7:3 8:1", list(ME, peer -> false));
        removed.restore(ME, NINA);
        assertEquals("8:1", list(ME, peer -> false));
    }

    @Test
    public void theBiggestNumberComesFirst() {
        cache(ME, NINA, 1, 2);
        cache(ME, OLEG, 1, 2, 3);
        cache(ME, 9, 1, 2);
        for (long peer : new long[]{NINA, OLEG, 9}) {
            removed.removeDates(ME, peer, 0, 1000);
        }
        assertEquals("8:3 7:2 9:2", list(ME, peer -> false));
    }

    /** A chat shows no such message, so restoring it brings nothing back. */
    @Test
    public void leavesOutMessagesWithoutContent() {
        cache(ME, NINA, 1);
        AetherMessage empty = new AetherMessage();
        empty.peer = NINA;
        empty.messageId = 2;
        empty.date = 200;
        cache.saveWindow(ME, NINA, new AetherRanges.Range(1, 100), List.of(empty), 0);
        removed.removeDates(ME, NINA, 0, 1000);
        assertEquals("7:1", list(ME, peer -> false));
    }

    @Test
    public void leavesOutHiddenChats() {
        cache(ME, NINA, 1, 2);
        cache(ME, OLEG, 1);
        removed.removeDates(ME, NINA, 0, 1000);
        removed.removeDates(ME, OLEG, 0, 1000);
        assertEquals("8:1", list(ME, peer -> peer == NINA));
        assertEquals(1, AetherRemovedChats.total(AetherRemovedChats.list(cache, removed, ME, peer -> peer == NINA)));
        assertEquals(3, AetherRemovedChats.total(AetherRemovedChats.list(cache, removed, ME, peer -> false)));
        assertEquals(0, AetherRemovedChats.total(List.of()));
        // The file has every chat, and doesn't say which one is hidden
        assertTrue(removed.export(ME).contains("\"peer\":7"));
    }
}
