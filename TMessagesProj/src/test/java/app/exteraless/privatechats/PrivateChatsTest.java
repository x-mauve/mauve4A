package app.exteraless.privatechats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

public class PrivateChatsTest {

    @Test
    public void listsWithoutHiddenChatsAreNotCopied() {
        final ArrayList<Long> items = new ArrayList<>(Arrays.asList(1L, 2L, 3L));
        assertSame(items, PrivateChats.without(items, id -> id, id -> false));
    }

    @Test
    public void hiddenChatsAreLeftOutInOrder() {
        final ArrayList<Long> items = new ArrayList<>(Arrays.asList(1L, -2L, 3L, -4L, 5L));
        assertEquals(Arrays.asList(1L, 3L, 5L), PrivateChats.without(items, id -> id, id -> id < 0));
        assertEquals("the source list stays as it was", 5, items.size());
        assertEquals(Collections.emptyList(), PrivateChats.without(items, id -> id, id -> true));
    }
}
