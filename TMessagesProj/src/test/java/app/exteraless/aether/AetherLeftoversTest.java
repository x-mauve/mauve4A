package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class AetherLeftoversTest {

    private static final long ME = 1;
    private static final long NINA = 7;

    private final FakeCache cache = new FakeCache();
    private final AetherRemoved removed = new AetherRemoved(new FakeRemovedStore(), () -> 0, Runnable::run);

    private static AetherMessage message(int id, String text) {
        AetherMessage message = new AetherMessage();
        message.peer = NINA;
        message.messageId = id;
        message.from = NINA;
        message.date = 1000 + id;
        message.text = text;
        return message;
    }

    private void save(AetherMessage... messages) {
        cache.saveWindow(ME, NINA, new AetherRanges.Range(1, AetherRanges.OPEN), Arrays.asList(messages), 0);
    }

    private AetherLeftovers leftovers() {
        return AetherLeftovers.of(cache, removed, ME, NINA);
    }

    @Test
    public void theNewestIsShown() {
        save(message(10, "one"), message(20, "two"));
        assertEquals(20, leftovers().newest.messageId);
        assertFalse(leftovers().allRemoved);
    }

    @Test
    public void whatThePersonRemovedIsSkipped() {
        save(message(10, "one"), message(20, "two"), message(30, ""));
        removed.remove(ME, NINA, Collections.singletonList(20));
        assertEquals(10, leftovers().newest.messageId);
        assertFalse(leftovers().allRemoved);
    }

    /** The feed may still bring something, so this isn't the end of the chat. */
    @Test
    public void nothingKnownIsNotTheSameAsAllRemoved() {
        assertNull(leftovers().newest);
        assertFalse(leftovers().allRemoved);
        save(message(30, ""));
        assertNull(leftovers().newest);
        assertFalse(leftovers().allRemoved);
    }

    @Test
    public void allRemovedMeansNothingToShow() {
        save(message(10, "one"), message(20, "two"));
        removed.removeDates(ME, NINA, 0, 5000);
        assertNull(leftovers().newest);
        assertTrue(leftovers().allRemoved);
    }

    @Test
    public void looksBehindManyRemovedOnes() {
        List<AetherMessage> many = new ArrayList<>();
        for (int id = 1; id <= 400; id++) {
            many.add(message(id, "text"));
        }
        save(many.toArray(new AetherMessage[0]));
        removed.removeDates(ME, NINA, 1002, 5000);
        assertEquals(1, leftovers().newest.messageId);
    }

    @Test
    public void anEmptiedChatStandsInTheListWhileItHasOrMayGetSomething() {
        assertEquals(AetherLeftovers.Place.LISTED, leftovers().place(true));
        assertEquals(AetherLeftovers.Place.NONE, leftovers().place(false));
        save(message(10, "one"));
        assertEquals(AetherLeftovers.Place.LISTED, leftovers().place(true));
        assertEquals(AetherLeftovers.Place.LISTED, leftovers().place(false));
    }

    /** It leaves the list, but isn't forgotten: the messages can be restored. */
    @Test
    public void anEmptiedChatComesBackWithItsMessages() {
        save(message(10, "one"));
        removed.remove(ME, NINA, Collections.singletonList(10));
        assertEquals(AetherLeftovers.Place.HIDDEN, leftovers().place(true));
        assertEquals(AetherLeftovers.Place.HIDDEN, leftovers().place(false));
        removed.restore(ME, NINA);
        assertEquals(AetherLeftovers.Place.LISTED, leftovers().place(false));
    }
}
