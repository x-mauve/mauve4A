package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;

public class AetherChatQueueTest {

    private static final long ME = 1;
    private static final long OTHER = 2;

    /** Tasks that a thread has taken but not finished. */
    private final Queue<Runnable> threads = new ArrayDeque<>();
    private final AetherChatQueue queue = new AetherChatQueue(threads::add);
    private final List<String> done = new ArrayList<>();

    private void add(long userId, long peer, String name) {
        queue.add(userId, peer, () -> done.add(name));
    }

    private void finishOne() {
        threads.remove().run();
    }

    private void finishAll() {
        while (!threads.isEmpty()) {
            finishOne();
        }
    }

    @Test
    public void requestsOfOneChatWaitForEachOther() {
        add(ME, 7, "first");
        add(ME, 7, "second");
        assertEquals(1, threads.size());
        finishOne();
        assertEquals(Arrays.asList("first"), done);
        assertEquals(1, threads.size());
        finishAll();
        assertEquals(Arrays.asList("first", "second"), done);
    }

    /** Passes of several accounts on a slow network would take every thread that the chats have. */
    @Test
    public void workOnAnAccountDoesNotTakeAThreadFromTheChats() {
        Queue<Runnable> background = new ArrayDeque<>();
        AetherChatQueue queue = new AetherChatQueue(threads::add, background::add);
        queue.addForAccount(ME, () -> done.add("pass"));
        queue.addForAccount(ME, () -> done.add("clearing"));
        assertEquals(0, threads.size());
        assertEquals(1, background.size());
        queue.add(ME, 7, () -> done.add("chat"));
        finishAll();
        assertEquals(Arrays.asList("chat"), done);
        // Logging out waits for it like for a chat
        queue.close(ME, () -> done.add("erased"));
        assertEquals(0, threads.size());
        background.remove().run();
        finishAll();
        assertEquals(Arrays.asList("chat", "pass", "erased"), done);
        assertEquals(0, background.size());
    }

    @Test
    public void otherChatsAndAccountsDoNotWait() {
        add(ME, 7, "first");
        add(ME, 8, "other chat");
        add(OTHER, 7, "other account");
        assertEquals(3, threads.size());
    }

    @Test
    public void aFailedRequestDoesNotStopTheChat() {
        queue.add(ME, 7, () -> {
            throw new IllegalStateException();
        });
        add(ME, 7, "second");
        try {
            finishOne();
        } catch (IllegalStateException ignored) {
        }
        finishAll();
        assertEquals(Arrays.asList("second"), done);
    }

    @Test
    public void closingWaitsForWhatRunsAndDropsTheRest() {
        add(ME, 7, "running");
        add(ME, 7, "waiting");
        add(ME, 8, "running too");
        queue.close(ME, () -> done.add("closed"));
        assertEquals(2, threads.size());
        finishOne();
        assertEquals(1, threads.size());
        finishAll();
        assertEquals(Arrays.asList("running", "running too", "closed"), done);
    }

    @Test
    public void closingAnIdleAccountRunsAtOnce() {
        queue.close(ME, () -> done.add("closed"));
        finishAll();
        assertEquals(Arrays.asList("closed"), done);
    }

    @Test
    public void closingLeavesOtherAccountsAlone() {
        add(OTHER, 7, "running");
        add(OTHER, 7, "waiting");
        queue.close(ME, () -> done.add("closed"));
        assertEquals(2, threads.size());
        finishAll();
        assertTrue(done.containsAll(Arrays.asList("running", "waiting", "closed")));
    }

    @Test
    public void theAccountCanComeBack() {
        add(ME, 7, "before");
        queue.close(ME, () -> done.add("closed"));
        add(ME, 7, "after");
        add(ME, 8, "after too");
        finishOne();
        assertEquals(Arrays.asList("before"), done);
        assertEquals(1, threads.size());
        finishAll();
        assertEquals(Arrays.asList("before", "closed", "after", "after too"), done);
    }
}
