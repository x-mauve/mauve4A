package app.exteraless.privatechats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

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

    @Test
    public void onlyChatsThatChangedSidesAreUpdated() {
        final Set<Long> before = new HashSet<>(Arrays.asList(1L, 2L));
        final Set<Long> after = new HashSet<>(Arrays.asList(2L, 3L));
        assertEquals(Collections.singleton(3L), PrivateChats.minus(after, before));
        assertEquals(Collections.singleton(1L), PrivateChats.minus(before, after));
        assertEquals("the sets stay as they were", new HashSet<>(Arrays.asList(1L, 2L)), before);
    }

    @Test
    public void reorderingKeepsPinsThatAreNotShown() {
        final ArrayList<Long> before = new ArrayList<>(Arrays.asList(1L, -2L, 3L, -4L));
        assertEquals(Arrays.asList(3L, 1L, -2L, -4L),
                PrivateChats.keepHidden(new ArrayList<>(Arrays.asList(3L, 1L)), before, id -> id < 0));
        assertEquals("an unpinned chat stays unpinned", Arrays.asList(3L, -2L, -4L),
                PrivateChats.keepHidden(new ArrayList<>(Collections.singletonList(3L)), before, id -> id < 0));
        assertEquals("nothing is added twice", Arrays.asList(-2L, 1L, -4L),
                PrivateChats.keepHidden(new ArrayList<>(Arrays.asList(-2L, 1L)), before, id -> id < 0));
    }
}
