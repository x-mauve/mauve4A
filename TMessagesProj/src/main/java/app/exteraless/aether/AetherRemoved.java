package app.exteraless.aether;

import org.telegram.messenger.FileLog;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * Deleted messages that the person removed from mauve. Records are never erased, only marked as
 * restored: this way lists from two phones can be merged without bringing removed messages back.
 */
final class AetherRemoved {

    /** Equal keys: userId, peer, id. */
    static final class Message {
        final long peer;
        final int id;
        final boolean removed;
        /** Unix seconds. */
        final long changedAt;

        Message(long peer, int id, boolean removed, long changedAt) {
            this.peer = peer;
            this.id = id;
            this.removed = removed;
            this.changedAt = changedAt;
        }
    }

    /** Dates, both ends included. Equal keys: userId, peer, from, to. */
    static final class Range {
        final long peer;
        final int from;
        final int to;
        final boolean removed;
        /** Unix seconds. */
        final long changedAt;

        Range(long peer, int from, int to, boolean removed, long changedAt) {
            this.peer = peer;
            this.from = from;
            this.to = to;
            this.removed = removed;
            this.changedAt = changedAt;
        }
    }

    interface Store {
        List<Message> messages(long userId);

        List<Range> ranges(long userId);

        /** One transaction, replaces by key. */
        void put(long userId, List<Message> messages, List<Range> ranges);

        void deleteAccount(long userId);
    }

    /** The records of one chat. */
    private static final class Chat {
        final Map<Integer, Message> messages = new HashMap<>();
        final List<Range> ranges = new ArrayList<>();

        /** Null for none with the same ends. */
        Range range(int from, int to) {
            for (Range range : ranges) {
                if (range.from == from && range.to == to) {
                    return range;
                }
            }
            return null;
        }

        void put(Range range) {
            ranges.removeIf(old -> old.from == range.from && old.to == range.to);
            ranges.add(range);
        }

        /**
         * The last change wins, be it of the message or of its date: a list from another phone may
         * hold an old removal under other dates than the ones restored here.
         */
        boolean isRemoved(int messageId, int date) {
            Message message = messages.get(messageId);
            boolean removed = message != null && message.removed;
            long changedAt = message != null ? message.changedAt : 0;
            for (Range range : ranges) {
                if (range.from <= date && date <= range.to && isNewer(range.removed, range.changedAt, removed, changedAt)) {
                    removed = range.removed;
                    changedAt = range.changedAt;
                }
            }
            return removed;
        }

        /**
         * The time of a change made here. A merged record may come from a phone whose clock is ahead,
         * and what the person does now is later all the same.
         */
        long nextChange(long now) {
            long last = 0;
            for (Message message : messages.values()) {
                last = Math.max(last, message.changedAt);
            }
            for (Range range : ranges) {
                last = Math.max(last, range.changedAt);
            }
            return Math.max(now, last + 1);
        }
    }

    private static AetherRemoved instance;

    private final Store store;
    private final LongSupplier clockSeconds;
    private final Executor writer;
    /** By user, then by peer. Guarded by this, and every write is queued under the same lock to keep the order. */
    private final Map<Long, Map<Long, Chat>> accounts = new HashMap<>();

    AetherRemoved(Store store, LongSupplier clockSeconds) {
        this(store, clockSeconds, oneThread());
    }

    /** @param writer has to run the tasks one by one, in the order they came */
    AetherRemoved(Store store, LongSupplier clockSeconds, Executor writer) {
        this.store = store;
        this.clockSeconds = clockSeconds;
        this.writer = writer;
    }

    private static Executor oneThread() {
        ThreadPoolExecutor executor = new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(), runnable -> new Thread(runnable, "aether-removed"));
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    static synchronized AetherRemoved get() {
        if (instance == null) {
            instance = new AetherRemoved(RemovedDatabase.open(), () -> System.currentTimeMillis() / 1000);
        }
        return instance;
    }

    synchronized void remove(long userId, long peer, Collection<Integer> ids) {
        Chat chat = chat(userId, peer);
        long changedAt = chat.nextChange(clockSeconds.getAsLong());
        List<Message> changed = new ArrayList<>(ids.size());
        for (int id : ids) {
            Message message = new Message(peer, id, true, changedAt);
            chat.messages.put(id, message);
            changed.add(message);
        }
        save(userId, changed, new ArrayList<>());
    }

    synchronized void removeDates(long userId, long peer, int from, int to) {
        Chat chat = chat(userId, peer);
        Range range = new Range(peer, from, to, true, chat.nextChange(clockSeconds.getAsLong()));
        chat.put(range);
        List<Range> changed = new ArrayList<>();
        changed.add(range);
        save(userId, new ArrayList<>(), changed);
    }

    /** Safe to call for every message of a chat on the UI thread: only the first call reads the disk. */
    synchronized boolean isRemoved(long userId, long peer, int messageId, int date) {
        Chat chat = account(userId).get(peer);
        return chat != null && chat.isRemoved(messageId, date);
    }

    synchronized void restore(long userId, long peer) {
        Chat chat = account(userId).get(peer);
        if (chat != null) {
            List<Chat> chats = new ArrayList<>();
            chats.add(chat);
            restore(userId, chats);
        }
    }

    /** @return the chats that had something to restore */
    synchronized Set<Long> restoreAll(long userId) {
        return restore(userId, account(userId).values());
    }

    /** Whether there is anything to export, be it only records of what was restored. */
    synchronized boolean hasRecords(long userId) {
        for (Chat chat : account(userId).values()) {
            if (!chat.messages.isEmpty() || !chat.ranges.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Every record, the restored ones too: another phone has to restore them as well. */
    synchronized String export(long userId) {
        List<Message> messages = new ArrayList<>();
        List<Range> ranges = new ArrayList<>();
        for (Chat chat : account(userId).values()) {
            messages.addAll(chat.messages.values());
            ranges.addAll(chat.ranges);
        }
        return AetherRemovedFile.write(userId, messages, ranges);
    }

    /** The later change wins. @return how many records changed */
    synchronized int merge(long userId, AetherRemovedFile.Parsed parsed) {
        List<Message> messages = new ArrayList<>();
        for (Message message : parsed.messages) {
            Chat chat = chat(userId, message.peer);
            Message old = chat.messages.get(message.id);
            if (old == null || isNewer(message.removed, message.changedAt, old.removed, old.changedAt)) {
                chat.messages.put(message.id, message);
                messages.add(message);
            }
        }
        List<Range> ranges = new ArrayList<>();
        for (Range range : parsed.ranges) {
            Chat chat = chat(userId, range.peer);
            Range old = chat.range(range.from, range.to);
            if (old == null || isNewer(range.removed, range.changedAt, old.removed, old.changedAt)) {
                chat.put(range);
                ranges.add(range);
            }
        }
        save(userId, messages, ranges);
        return messages.size() + ranges.size();
    }

    /** Of two changes in one second the restoring one wins, so that two phones with the same records show the same. */
    private static boolean isNewer(boolean removed, long changedAt, boolean oldRemoved, long oldChangedAt) {
        return changedAt > oldChangedAt || changedAt == oldChangedAt && oldRemoved && !removed;
    }

    synchronized void onLogout(long userId) {
        // An empty account and not a missing one: until the write is done the store still has the old records
        accounts.put(userId, new HashMap<>());
        write(() -> store.deleteAccount(userId));
    }

    private Set<Long> restore(long userId, Collection<Chat> chats) {
        long now = clockSeconds.getAsLong();
        List<Message> messages = new ArrayList<>();
        List<Range> ranges = new ArrayList<>();
        for (Chat chat : chats) {
            long changedAt = chat.nextChange(now);
            for (Map.Entry<Integer, Message> entry : chat.messages.entrySet()) {
                Message old = entry.getValue();
                if (old.removed) {
                    Message message = new Message(old.peer, old.id, false, changedAt);
                    entry.setValue(message);
                    messages.add(message);
                }
            }
            for (int i = 0; i < chat.ranges.size(); i++) {
                Range old = chat.ranges.get(i);
                if (old.removed) {
                    Range range = new Range(old.peer, old.from, old.to, false, changedAt);
                    chat.ranges.set(i, range);
                    ranges.add(range);
                }
            }
        }
        save(userId, messages, ranges);
        Set<Long> peers = new HashSet<>();
        messages.forEach(message -> peers.add(message.peer));
        ranges.forEach(range -> peers.add(range.peer));
        return peers;
    }

    private Map<Long, Chat> account(long userId) {
        Map<Long, Chat> account = accounts.get(userId);
        if (account == null) {
            account = read(userId);
            accounts.put(userId, account);
        }
        return account;
    }

    private Map<Long, Chat> read(long userId) {
        Map<Long, Chat> account = new HashMap<>();
        try {
            for (Message message : store.messages(userId)) {
                account.computeIfAbsent(message.peer, peer -> new Chat()).messages.put(message.id, message);
            }
            for (Range range : store.ranges(userId)) {
                account.computeIfAbsent(range.peer, peer -> new Chat()).ranges.add(range);
            }
        } catch (RuntimeException e) {
            // On a full disk a database may not even open. The records stay in it: writes go by key
            FileLog.e("aether: removed messages weren't read: " + e.getClass().getSimpleName());
        }
        return account;
    }

    private Chat chat(long userId, long peer) {
        return account(userId).computeIfAbsent(peer, id -> new Chat());
    }

    private void save(long userId, List<Message> messages, List<Range> ranges) {
        if (!messages.isEmpty() || !ranges.isEmpty()) {
            write(() -> store.put(userId, messages, ranges));
        }
    }

    private void write(Runnable task) {
        writer.execute(() -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                // A full disk must not take the app down. Only the type: the text may name the row
                FileLog.e("aether: removed messages weren't saved: " + e.getClass().getSimpleName());
            }
        });
    }
}
