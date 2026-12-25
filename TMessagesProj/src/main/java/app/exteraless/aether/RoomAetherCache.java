package app.exteraless.aether;

import androidx.room.Room;

import org.telegram.messenger.ApplicationLoader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class RoomAetherCache implements AetherCache {

    private static RoomAetherCache instance;

    private final AetherDatabase.Dao dao;

    RoomAetherCache(AetherDatabase database) {
        dao = database.dao();
    }

    static synchronized AetherCache get() {
        if (instance == null) {
            instance = new RoomAetherCache(Room.databaseBuilder(
                            ApplicationLoader.applicationContext, AetherDatabase.class, AetherDatabase.NAME)
                    // The quote of a reply reads one message on the UI thread
                    .allowMainThreadQueries()
                    .build());
        }
        return instance;
    }

    /** Without it there is nothing to read, and who never used Aether gets no database. */
    static synchronized boolean exists() {
        return instance != null || ApplicationLoader.applicationContext.getDatabasePath(AetherDatabase.NAME).exists();
    }

    @Override
    public List<AetherMessage> messages(long userId, long peer, int minId, int maxId) {
        return read(dao.messages(userId, peer, minId, maxId));
    }

    @Override
    public List<AetherMessage> latest(long userId, long peer, int limit) {
        List<AetherMessage> latest = read(dao.newest(userId, peer, limit));
        Collections.reverse(latest);
        return latest;
    }

    @Override
    public List<AetherMessage> older(long userId, long peer, int beforeId, int limit) {
        return read(dao.older(userId, peer, beforeId, limit));
    }

    @Override
    public AetherMessage message(long userId, long peer, int messageId) {
        AetherDatabase.MessageRow row = dao.message(userId, peer, messageId);
        return row != null ? row.toMessage() : null;
    }

    @Override
    public int epoch(long userId) {
        return dao.epoch(userId);
    }

    @Override
    public List<AetherRanges.Range> covered(long userId, long peer) {
        return dao.covered(userId, peer);
    }

    @Override
    public void saveWindow(long userId, long peer, AetherRanges.Range answered, List<AetherMessage> messages, int epoch) {
        List<AetherDatabase.MessageRow> rows = new ArrayList<>(messages.size());
        for (AetherMessage message : messages) {
            rows.add(AetherDatabase.MessageRow.of(userId, peer, message));
        }
        dao.saveWindow(userId, peer, answered, rows, epoch);
    }

    @Override
    public SyncState syncState(long userId) {
        AetherDatabase.SyncRow row = dao.syncState(userId);
        return row != null ? new SyncState(row.deviceId, row.cursor, row.epoch, row.lastSuccessAt, row.firstPassDone)
                : new SyncState(null, null, 0, 0, false);
    }

    @Override
    public void saveFeed(long userId, List<AetherMessage> messages, SyncState next) {
        List<AetherDatabase.MessageRow> rows = new ArrayList<>(messages.size());
        for (AetherMessage message : messages) {
            rows.add(AetherDatabase.MessageRow.of(userId, message.peer, message));
        }
        AetherDatabase.SyncRow state = new AetherDatabase.SyncRow();
        state.userId = userId;
        state.deviceId = next.deviceId;
        state.cursor = next.cursor;
        state.epoch = next.epoch;
        state.lastSuccessAt = next.lastSuccessAt;
        state.firstPassDone = next.firstPassDone;
        dao.saveFeed(rows, state);
    }

    @Override
    public void clear(long userId) {
        dao.clear(userId);
    }

    @Override
    public int count(long userId) {
        return dao.count(userId);
    }

    @Override
    public void deleteAccount(long userId) {
        dao.deleteAccount(userId);
    }

    private static List<AetherMessage> read(List<AetherDatabase.MessageRow> rows) {
        List<AetherMessage> messages = new ArrayList<>(rows.size());
        for (AetherDatabase.MessageRow row : rows) {
            messages.add(row.toMessage());
        }
        return messages;
    }

    @Override
    public void forEachKey(long userId, KeyVisitor visitor) {
        for (AetherDatabase.KeyRow row : dao.keys(userId)) {
            visitor.visit(row.peer, row.messageId, (int) row.date);
        }
    }
}
