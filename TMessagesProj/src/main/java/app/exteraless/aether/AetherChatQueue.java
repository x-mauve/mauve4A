package app.exteraless.aether;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.Executor;

/**
 * Loads one chat at a time, so two portions of it never ask for the same range. Chats don't wait for
 * each other.
 */
final class AetherChatQueue {

    private static final class Account {
        /** What waits, by peer. A chat is here as long as something of it runs. */
        final Map<Long, Queue<Runnable>> chats = new HashMap<>();
        /** Null unless the account is being closed. */
        Runnable last;
        /** What came after the account was closed. */
        final List<Runnable> later = new ArrayList<>();
    }

    /** Where work on a whole account waits. No chat has this ID. */
    private static final long ALL_CHATS = 0;

    private final Executor executor;
    private final Executor accountExecutor;
    private final Map<Long, Account> accounts = new HashMap<>();

    AetherChatQueue(Executor executor) {
        this(executor, executor);
    }

    /** @param accountExecutor for work on whole accounts, which may take long and that nobody waits for */
    AetherChatQueue(Executor executor, Executor accountExecutor) {
        this.executor = executor;
        this.accountExecutor = accountExecutor;
    }

    /** Runs work that isn't about one chat. Such tasks of an account wait for each other, the chats don't wait for them. */
    void addForAccount(long userId, Runnable task) {
        add(userId, ALL_CHATS, task);
    }

    synchronized void add(long userId, long peer, Runnable task) {
        Account account = accounts.computeIfAbsent(userId, id -> new Account());
        if (account.last != null) {
            account.later.add(() -> add(userId, peer, task));
            return;
        }
        Queue<Runnable> waiting = account.chats.get(peer);
        if (waiting != null) {
            waiting.add(task);
            return;
        }
        account.chats.put(peer, new ArrayDeque<>());
        start(userId, peer, task);
    }

    /**
     * Forgets what waits and lets what runs come to its end.
     *
     * @param last runs after that, and before anything that is added from now on
     */
    synchronized void close(long userId, Runnable last) {
        Account account = accounts.computeIfAbsent(userId, id -> new Account());
        if (account.last != null) {
            account.later.clear();
            account.later.add(() -> close(userId, last));
            return;
        }
        account.last = last;
        for (Queue<Runnable> waiting : account.chats.values()) {
            waiting.clear();
        }
        if (account.chats.isEmpty()) {
            startLast(userId, last);
        }
    }

    private void start(long userId, long peer, Runnable task) {
        (peer == ALL_CHATS ? accountExecutor : executor).execute(() -> {
            try {
                task.run();
            } finally {
                onDone(userId, peer);
            }
        });
    }

    private synchronized void onDone(long userId, long peer) {
        Account account = accounts.get(userId);
        Runnable next = account.chats.get(peer).poll();
        if (next != null) {
            start(userId, peer, next);
            return;
        }
        account.chats.remove(peer);
        if (!account.chats.isEmpty()) {
            return;
        }
        if (account.last != null) {
            startLast(userId, account.last);
        } else {
            accounts.remove(userId);
        }
    }

    private void startLast(long userId, Runnable last) {
        executor.execute(() -> {
            try {
                last.run();
            } finally {
                reopen(userId);
            }
        });
    }

    private synchronized void reopen(long userId) {
        for (Runnable task : accounts.remove(userId).later) {
            task.run();
        }
    }
}
