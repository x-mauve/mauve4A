package app.exteraless.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class TrackQueueTest {

    private final TrackQueue<String> queue = new TrackQueue<>(String::equalsIgnoreCase);

    @Test
    public void addFirstGoesAheadAndKeepsTheOrder() {
        queue.addLast(Arrays.asList("a", "b"), false);
        queue.addFirst(Arrays.asList("c", "d"));
        assertEquals(Arrays.asList("c", "d", "a", "b"), queue.tracks(false));
    }

    @Test
    public void addLastFillsTheRequestedPart() {
        queue.addLast(Collections.singletonList("a"), false);
        queue.addLast(Arrays.asList("b", "c"), true);
        assertEquals(Collections.singletonList("a"), queue.tracks(false));
        assertEquals(Arrays.asList("b", "c"), queue.tracks(true));
    }

    @Test
    public void queueingAgainMovesTheTrack() {
        queue.addLast(Arrays.asList("a", "b"), false);
        queue.addLast(Collections.singletonList("c"), true);
        queue.addFirst(Collections.singletonList("C"));
        queue.addLast(Collections.singletonList("a"), false);
        assertEquals(Arrays.asList("C", "b", "a"), queue.tracks(false));
        assertTrue(queue.tracks(true).isEmpty());
    }

    @Test
    public void repeatsWithinABatchAreDropped() {
        queue.addFirst(Arrays.asList("a", "A", "b"));
        assertEquals(Arrays.asList("a", "b"), queue.tracks(false));
    }

    @Test
    public void peekSkipsWhatCannotPlayAndLeavesItQueued() {
        queue.addLast(Arrays.asList("a", "b"), false);
        assertEquals("b", queue.peek(false, track -> !track.equals("a")));
        assertNull(queue.peek(false, track -> false));
        assertNull(queue.peek(true, track -> true));
        assertEquals(Arrays.asList("a", "b"), queue.tracks(false));
    }

    @Test
    public void moveStaysInBounds() {
        queue.addLast(Arrays.asList("a", "b", "c"), false);
        assertTrue(queue.move(false, 0, 2));
        assertEquals(Arrays.asList("b", "c", "a"), queue.tracks(false));
        assertFalse(queue.move(false, 1, 1));
        assertFalse(queue.move(false, 0, 3));
        assertFalse(queue.move(true, 0, 1));
    }

    @Test
    public void removeAndClear() {
        queue.addLast(Arrays.asList("a", "b"), false);
        queue.addLast(Arrays.asList("c", "d"), true);
        assertTrue(queue.remove("c"));
        assertFalse(queue.remove("c"));
        queue.removeIf(track -> track.equals("a"));
        assertEquals(Collections.singletonList("b"), queue.tracks(false));
        queue.clear(false);
        assertTrue(queue.tracks(false).isEmpty());
        assertEquals(Collections.singletonList("d"), queue.tracks(true));
        queue.clear();
        assertTrue(queue.tracks(true).isEmpty());
    }
}
