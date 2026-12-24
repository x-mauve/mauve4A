package app.exteraless.aether;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The database of removed messages, in memory. */
final class FakeRemovedStore implements AetherRemoved.Store {

    private final Map<Long, Map<String, AetherRemoved.Message>> messages = new HashMap<>();
    private final Map<Long, Map<String, AetherRemoved.Range>> ranges = new HashMap<>();
    int reads;
    boolean failNext;
    boolean failReads;

    @Override
    public synchronized List<AetherRemoved.Message> messages(long userId) {
        reads++;
        if (failReads) {
            throw new IllegalStateException("disk full");
        }
        return new ArrayList<>(messages.getOrDefault(userId, Map.of()).values());
    }

    @Override
    public synchronized List<AetherRemoved.Range> ranges(long userId) {
        return new ArrayList<>(ranges.getOrDefault(userId, Map.of()).values());
    }

    @Override
    public synchronized void put(long userId, List<AetherRemoved.Message> newMessages, List<AetherRemoved.Range> newRanges) {
        if (failNext) {
            failNext = false;
            throw new IllegalStateException("disk full");
        }
        for (AetherRemoved.Message message : newMessages) {
            messages.computeIfAbsent(userId, id -> new HashMap<>()).put(message.peer + ":" + message.id, message);
        }
        for (AetherRemoved.Range range : newRanges) {
            ranges.computeIfAbsent(userId, id -> new HashMap<>()).put(range.peer + ":" + range.from + ":" + range.to, range);
        }
    }

    @Override
    public synchronized void deleteAccount(long userId) {
        messages.remove(userId);
        ranges.remove(userId);
    }
}
