package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;

import app.exteraless.aether.AetherRemoved.Message;

public class AetherRemovedTest {

    private static final long ME = 1;
    private static final long OTHER_ME = 2;
    private static final long PEER = 7;
    private static final long OTHER_PEER = 8;

    private static final class Clock implements LongSupplier {
        long now = 1000;

        @Override
        public long getAsLong() {
            return now;
        }
    }

    private final Clock clock = new Clock();
    private final FakeRemovedStore store = new FakeRemovedStore();
    private final AetherRemoved removed = new AetherRemoved(store, clock, Runnable::run);

    @Test
    public void removesOneMessage() {
        removed.remove(ME, PEER, List.of(5));
        assertTrue(removed.isRemoved(ME, PEER, 5, 100));
        assertFalse(removed.isRemoved(ME, PEER, 6, 100));
        assertFalse(removed.isRemoved(ME, OTHER_PEER, 5, 100));
    }

    @Test
    public void removesByDates() {
        removed.removeDates(ME, PEER, 0, 1000);
        assertTrue(removed.isRemoved(ME, PEER, 5, 1000));
        assertFalse(removed.isRemoved(ME, PEER, 6, 1001));
        assertFalse(removed.isRemoved(ME, OTHER_PEER, 5, 1000));
        removed.removeDates(ME, PEER, 2000, 3000);
        assertFalse(removed.isRemoved(ME, PEER, 7, 1999));
        assertTrue(removed.isRemoved(ME, PEER, 8, 2000));
    }

    @Test
    public void restoresOneChat() {
        removed.remove(ME, PEER, List.of(5));
        removed.removeDates(ME, PEER, 0, 1000);
        removed.remove(ME, OTHER_PEER, List.of(6));
        removed.removeDates(ME, OTHER_PEER, 0, 1000);
        removed.restore(ME, PEER);
        assertFalse(removed.isRemoved(ME, PEER, 5, 5000));
        assertFalse(removed.isRemoved(ME, PEER, 9, 500));
        assertTrue(removed.isRemoved(ME, OTHER_PEER, 6, 5000));
        assertTrue(removed.isRemoved(ME, OTHER_PEER, 9, 500));
    }

    @Test
    public void restoresEverything() {
        removed.remove(ME, PEER, List.of(5));
        removed.removeDates(ME, OTHER_PEER, 0, 1000);
        removed.remove(OTHER_ME, PEER, List.of(5));
        removed.restoreAll(ME);
        assertFalse(removed.isRemoved(ME, PEER, 5, 5000));
        assertFalse(removed.isRemoved(ME, OTHER_PEER, 9, 500));
        assertTrue(removed.isRemoved(OTHER_ME, PEER, 5, 5000));
        assertEquals(1, store.messages(ME).size());
        assertEquals(1, store.ranges(ME).size());
    }

    @Test
    public void restoringKeepsTheRecords() {
        removed.remove(ME, PEER, List.of(5));
        removed.removeDates(ME, PEER, 0, 900);
        clock.now = 2000;
        removed.restore(ME, PEER);
        Message record = store.messages(ME).get(0);
        assertFalse(record.removed);
        assertEquals(2000, record.changedAt);
        AetherRemoved.Range range = store.ranges(ME).get(0);
        assertFalse(range.removed);
        assertEquals(0, range.from);
        assertEquals(900, range.to);
        assertEquals(2000, range.changedAt);
    }

    /** Merging takes the later change, so a record that didn't change must not look newer. */
    @Test
    public void restoringAgainChangesNothing() {
        removed.remove(ME, PEER, List.of(5));
        clock.now = 2000;
        removed.restore(ME, PEER);
        clock.now = 3000;
        removed.restore(ME, PEER);
        removed.restoreAll(ME);
        assertEquals(2000, store.messages(ME).get(0).changedAt);
    }

    @Test
    public void canBeRemovedAgain() {
        removed.remove(ME, PEER, List.of(5));
        clock.now = 2000;
        removed.restore(ME, PEER);
        clock.now = 3000;
        removed.remove(ME, PEER, List.of(5));
        assertTrue(removed.isRemoved(ME, PEER, 5, 100));
        assertEquals(1, store.messages(ME).size());
        assertTrue(store.messages(ME).get(0).removed);
        assertEquals(3000, store.messages(ME).get(0).changedAt);
    }

    @Test
    public void canBeRemovedAgainInTheSameSecond() {
        removed.removeDates(ME, PEER, 0, 500);
        removed.restore(ME, PEER);
        removed.remove(ME, PEER, List.of(5));
        assertTrue(removed.isRemoved(ME, PEER, 5, 100));
        assertFalse(removed.isRemoved(ME, PEER, 6, 100));
        removed.restore(ME, PEER);
        removed.removeDates(ME, PEER, 0, 600);
        assertTrue(removed.isRemoved(ME, PEER, 5, 100));
        assertTrue(removed.isRemoved(ME, PEER, 6, 100));
    }

    @Test
    public void accountsDoNotMix() {
        removed.remove(ME, PEER, List.of(5));
        removed.removeDates(ME, PEER, 0, 1000);
        assertFalse(removed.isRemoved(OTHER_ME, PEER, 5, 500));
        removed.remove(OTHER_ME, PEER, List.of(6));
        removed.restoreAll(OTHER_ME);
        assertTrue(removed.isRemoved(ME, PEER, 5, 5000));
        assertTrue(removed.isRemoved(ME, PEER, 9, 500));
    }

    @Test
    public void survivesARestart() {
        removed.remove(ME, PEER, List.of(5, 6));
        removed.removeDates(ME, PEER, 0, 1000);
        AetherRemoved afterRestart = new AetherRemoved(store, clock, Runnable::run);
        assertTrue(afterRestart.isRemoved(ME, PEER, 5, 5000));
        assertTrue(afterRestart.isRemoved(ME, PEER, 6, 5000));
        assertTrue(afterRestart.isRemoved(ME, PEER, 7, 1000));
        assertFalse(afterRestart.isRemoved(ME, PEER, 7, 1001));
    }

    @Test
    public void loggingOutForgetsTheAccount() {
        removed.remove(ME, PEER, List.of(5));
        removed.removeDates(ME, PEER, 0, 1000);
        removed.remove(OTHER_ME, PEER, List.of(5));
        removed.onLogout(ME);
        assertFalse(removed.isRemoved(ME, PEER, 5, 500));
        assertTrue(store.messages(ME).isEmpty());
        assertTrue(store.ranges(ME).isEmpty());
        assertTrue(removed.isRemoved(OTHER_ME, PEER, 5, 5000));
        assertFalse(store.messages(OTHER_ME).isEmpty());
    }

    @Test
    public void readsTheStoreOnce() {
        for (int id = 0; id < 100; id++) {
            removed.isRemoved(ME, PEER, id, 500);
        }
        removed.remove(ME, PEER, List.of(5));
        assertEquals(1, store.reads);
    }

    /** The screen asks right after the tap, before anything has reached the disk. */
    @Test
    public void isRemovedBeforeItIsWritten() {
        Queue<Runnable> writes = new ArrayDeque<>();
        AetherRemoved slow = new AetherRemoved(store, clock, writes::add);
        slow.remove(ME, PEER, List.of(5));
        assertTrue(slow.isRemoved(ME, PEER, 5, 100));
        assertTrue(store.messages(ME).isEmpty());
        slow.restore(ME, PEER);
        assertFalse(slow.isRemoved(ME, PEER, 5, 100));
        writes.forEach(Runnable::run);
        assertFalse(store.messages(ME).get(0).removed);
    }

    /** The store still has the old records until the background gets to them. */
    @Test
    public void nothingComesBackWhileLoggingOutIsBeingWritten() {
        removed.remove(ME, PEER, List.of(5));
        Queue<Runnable> writes = new ArrayDeque<>();
        AetherRemoved slow = new AetherRemoved(store, clock, writes::add);
        slow.onLogout(ME);
        assertFalse(slow.isRemoved(ME, PEER, 5, 100));
        // Logged in again at once
        slow.remove(ME, PEER, List.of(6));
        writes.forEach(Runnable::run);
        assertFalse(slow.isRemoved(ME, PEER, 5, 100));
        assertTrue(slow.isRemoved(ME, PEER, 6, 100));
        assertEquals(1, store.messages(ME).size());
        assertEquals(6, store.messages(ME).get(0).id);
    }

    @Test
    public void aFailedWriteDoesNotStopTheNextOnes() {
        store.failNext = true;
        removed.remove(ME, PEER, List.of(5));
        removed.remove(ME, PEER, List.of(6));
        assertTrue(removed.isRemoved(ME, PEER, 5, 100));
        assertEquals(1, store.messages(ME).size());
    }

    /** On a full disk even opening a database fails, and the chat asks on the UI thread. */
    @Test
    public void aFailedReadLeavesTheListEmptyAndLosesNothing() {
        removed.remove(ME, PEER, List.of(5));
        store.failReads = true;
        AetherRemoved afterRestart = new AetherRemoved(store, clock, Runnable::run);
        assertFalse(afterRestart.isRemoved(ME, PEER, 5, 100));
        afterRestart.remove(ME, PEER, List.of(6));
        assertTrue(afterRestart.isRemoved(ME, PEER, 6, 100));
        store.failReads = false;
        AetherRemoved later = new AetherRemoved(store, clock, Runnable::run);
        assertTrue(later.isRemoved(ME, PEER, 5, 100));
        assertTrue(later.isRemoved(ME, PEER, 6, 100));
    }

    @Test
    public void writesInTheBackgroundInOrder() throws InterruptedException {
        AetherRemoved background = new AetherRemoved(store, clock);
        for (int id = 1; id <= 500; id++) {
            background.remove(ME, PEER, List.of(id));
        }
        background.restore(ME, PEER);
        background.onLogout(ME);
        background.remove(ME, PEER, List.of(777));
        for (int i = 0; i < 500 && !(store.messages(ME).size() == 1 && store.messages(ME).get(0).id == 777); i++) {
            Thread.sleep(10);
        }
        assertEquals(1, store.messages(ME).size());
        assertEquals(777, store.messages(ME).get(0).id);
    }

    @Test
    public void readsWhileOthersWrite() throws InterruptedException {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(3);
        List<Runnable> work = new ArrayList<>();
        work.add(() -> {
            for (int id = 1; id <= 3000; id++) {
                removed.remove(ME, PEER, List.of(id));
                // What was just removed must be seen at once, whatever the others do
                if (!removed.isRemoved(ME, PEER, id, 5000)) {
                    throw new AssertionError("lost " + id);
                }
            }
        });
        work.add(() -> {
            for (int day = 1; day <= 300; day++) {
                removed.removeDates(ME, PEER, day * 10, day * 10 + 5);
                removed.restore(ME, OTHER_PEER);
            }
        });
        work.add(() -> {
            for (int i = 0; i < 3000; i++) {
                removed.isRemoved(ME, PEER, i, i);
                removed.onLogout(OTHER_ME);
            }
        });
        for (Runnable task : work) {
            new Thread(() -> {
                try {
                    task.run();
                } catch (Throwable e) {
                    failure.compareAndSet(null, e);
                } finally {
                    done.countDown();
                }
            }).start();
        }
        assertTrue(done.await(30, TimeUnit.SECONDS));
        assertEquals(null, failure.get());
        assertEquals(3000, store.messages(ME).size());
        assertEquals(300, store.ranges(ME).size());
    }

    /** Chats whose messages come back, for the screens that show them. */
    @Test
    public void restoringEverythingNamesTheChats() {
        removed.remove(ME, PEER, List.of(5));
        removed.removeDates(ME, OTHER_PEER, 0, 1000);
        removed.restore(ME, OTHER_PEER);
        assertEquals(Set.of(PEER), removed.restoreAll(ME));
        assertEquals(Set.of(), removed.restoreAll(ME));
    }

    @Test
    public void knowsWhetherThereAreRecords() {
        assertFalse(removed.hasRecords(ME));
        // Leaves an empty chat behind, which is no record
        removed.remove(ME, PEER, List.of());
        assertFalse(removed.hasRecords(ME));
        removed.removeDates(ME, PEER, 0, 1000);
        assertTrue(removed.hasRecords(ME));
        assertFalse(removed.hasRecords(OTHER_ME));
        removed.restore(ME, PEER);
        assertTrue(removed.hasRecords(ME));
        removed.onLogout(ME);
        assertFalse(removed.hasRecords(ME));
    }
}
