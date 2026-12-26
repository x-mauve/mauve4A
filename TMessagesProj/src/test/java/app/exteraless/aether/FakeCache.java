package app.exteraless.aether;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/** The database of the server's messages, in memory. */
final class FakeCache implements AetherCache {

    private static final class Covered {
        int epoch;
        List<AetherRanges.Range> ranges = new ArrayList<>();
    }

    private final Map<String, NavigableMap<Integer, AetherMessage>> messages = new HashMap<>();
    private final Map<String, Covered> covered = new HashMap<>();
    private final Map<Long, SyncState> syncStates = new HashMap<>();
    boolean failNext;
    boolean failReads;

    private static String chat(long userId, long peer) {
        return userId + ":" + peer;
    }

    private void read() {
        if (failReads) {
            throw new IllegalStateException("disk full");
        }
    }

    private void write() {
        if (failNext) {
            failNext = false;
            throw new IllegalStateException("disk full");
        }
    }

    private void put(long userId, long peer, AetherMessage message) {
        messages.computeIfAbsent(chat(userId, peer), key -> new TreeMap<>()).put(message.messageId, message);
    }

    private NavigableMap<Integer, AetherMessage> chatMessages(long userId, long peer) {
        read();
        return messages.getOrDefault(chat(userId, peer), new TreeMap<>());
    }

    void setEpoch(long userId, int epoch) {
        SyncState state = syncState(userId);
        syncStates.put(userId, new SyncState(state.deviceId, state.cursor, epoch, state.lastSuccessAt, state.firstPassDone));
    }

    @Override
    public List<AetherMessage> messages(long userId, long peer, int minId, int maxId) {
        return new ArrayList<>(chatMessages(userId, peer).subMap(minId, true, maxId, true).values());
    }

    @Override
    public List<AetherMessage> latest(long userId, long peer, int limit) {
        List<AetherMessage> latest = older(userId, peer, Integer.MAX_VALUE, limit);
        Collections.reverse(latest);
        return latest;
    }

    @Override
    public List<AetherMessage> older(long userId, long peer, int beforeId, int limit) {
        List<AetherMessage> older = new ArrayList<>(chatMessages(userId, peer).headMap(beforeId, false).descendingMap().values());
        return new ArrayList<>(older.subList(0, Math.min(limit, older.size())));
    }

    @Override
    public AetherMessage message(long userId, long peer, int messageId) {
        return chatMessages(userId, peer).get(messageId);
    }

    @Override
    public int epoch(long userId) {
        return syncState(userId).epoch;
    }

    @Override
    public List<AetherRanges.Range> covered(long userId, long peer) {
        read();
        Covered chat = covered.get(chat(userId, peer));
        return chat != null && chat.epoch == epoch(userId) ? new ArrayList<>(chat.ranges) : new ArrayList<>();
    }

    @Override
    public void saveWindow(long userId, long peer, AetherRanges.Range answered, List<AetherMessage> newMessages, int epoch) {
        write();
        for (AetherMessage message : newMessages) {
            put(userId, peer, message);
        }
        if (epoch == epoch(userId)) {
            Covered chat = new Covered();
            chat.epoch = epoch;
            chat.ranges = AetherRanges.add(covered(userId, peer), answered);
            covered.put(chat(userId, peer), chat);
        }
    }

    @Override
    public SyncState syncState(long userId) {
        read();
        return syncStates.getOrDefault(userId, new SyncState(null, null, 0, 0, false));
    }

    @Override
    public void saveFeed(long userId, List<AetherMessage> newMessages, SyncState next) {
        write();
        for (AetherMessage message : newMessages) {
            put(userId, message.peer, message);
        }
        syncStates.put(userId, next);
    }

    @Override
    public void clear(long userId) {
        int epoch = epoch(userId);
        deleteAccount(userId);
        setEpoch(userId, epoch);
    }

    @Override
    public int count(long userId) {
        read();
        return messages.entrySet().stream().filter(chat -> chat.getKey().startsWith(userId + ":"))
                .mapToInt(chat -> chat.getValue().size()).sum();
    }

    @Override
    public void deleteAccount(long userId) {
        messages.keySet().removeIf(key -> key.startsWith(userId + ":"));
        covered.keySet().removeIf(key -> key.startsWith(userId + ":"));
        syncStates.remove(userId);
    }

    @Override
    public void forEachKey(long userId, KeyVisitor visitor) {
        read();
        for (Map.Entry<String, NavigableMap<Integer, AetherMessage>> chat : messages.entrySet()) {
            if (chat.getKey().startsWith(userId + ":")) {
                for (AetherMessage message : chat.getValue().values()) {
                    if (!message.isEmpty()) {
                        visitor.visit(message.peer, message.messageId, (int) message.date);
                    }
                }
            }
        }
    }
}
