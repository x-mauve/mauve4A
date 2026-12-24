package app.exteraless.aether;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Entity;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.Transaction;

import org.telegram.messenger.ApplicationLoader;

import java.util.ArrayList;
import java.util.List;

/** Apart from the cache of the server's messages: clearing that one must not bring removed messages back. */
@Database(entities = {RemovedDatabase.MessageRow.class, RemovedDatabase.RangeRow.class}, version = 1)
abstract class RemovedDatabase extends RoomDatabase {

    private static final String NAME = "mauve-removed-messages";

    @Entity(tableName = "removed_message", primaryKeys = {"userId", "peer", "messageId"})
    static class MessageRow {
        public long userId;
        public long peer;
        public int messageId;
        public boolean removed;
        public long changedAt;
    }

    @Entity(tableName = "removed_range", primaryKeys = {"userId", "peer", "dateFrom", "dateTo"})
    static class RangeRow {
        public long userId;
        public long peer;
        public int dateFrom;
        public int dateTo;
        public boolean removed;
        public long changedAt;
    }

    @androidx.room.Dao
    abstract static class Dao implements AetherRemoved.Store {

        @Query("SELECT * FROM removed_message WHERE userId = :userId")
        abstract List<MessageRow> messageRows(long userId);

        @Query("SELECT * FROM removed_range WHERE userId = :userId")
        abstract List<RangeRow> rangeRows(long userId);

        @Insert(onConflict = OnConflictStrategy.REPLACE)
        abstract void insertMessages(List<MessageRow> rows);

        @Insert(onConflict = OnConflictStrategy.REPLACE)
        abstract void insertRanges(List<RangeRow> rows);

        @Query("DELETE FROM removed_message WHERE userId = :userId")
        abstract void deleteMessages(long userId);

        @Query("DELETE FROM removed_range WHERE userId = :userId")
        abstract void deleteRanges(long userId);

        @Override
        public List<AetherRemoved.Message> messages(long userId) {
            List<AetherRemoved.Message> messages = new ArrayList<>();
            for (MessageRow row : messageRows(userId)) {
                messages.add(new AetherRemoved.Message(row.peer, row.messageId, row.removed, row.changedAt));
            }
            return messages;
        }

        @Override
        public List<AetherRemoved.Range> ranges(long userId) {
            List<AetherRemoved.Range> ranges = new ArrayList<>();
            for (RangeRow row : rangeRows(userId)) {
                ranges.add(new AetherRemoved.Range(row.peer, row.dateFrom, row.dateTo, row.removed, row.changedAt));
            }
            return ranges;
        }

        @Override
        @Transaction
        public void put(long userId, @NonNull List<AetherRemoved.Message> messages, @NonNull List<AetherRemoved.Range> ranges) {
            List<MessageRow> messageRows = new ArrayList<>(messages.size());
            for (AetherRemoved.Message message : messages) {
                MessageRow row = new MessageRow();
                row.userId = userId;
                row.peer = message.peer;
                row.messageId = message.id;
                row.removed = message.removed;
                row.changedAt = message.changedAt;
                messageRows.add(row);
            }
            List<RangeRow> rangeRows = new ArrayList<>(ranges.size());
            for (AetherRemoved.Range range : ranges) {
                RangeRow row = new RangeRow();
                row.userId = userId;
                row.peer = range.peer;
                row.dateFrom = range.from;
                row.dateTo = range.to;
                row.removed = range.removed;
                row.changedAt = range.changedAt;
                rangeRows.add(row);
            }
            insertMessages(messageRows);
            insertRanges(rangeRows);
        }

        @Override
        @Transaction
        public void deleteAccount(long userId) {
            deleteMessages(userId);
            deleteRanges(userId);
        }
    }

    abstract Dao dao();

    static AetherRemoved.Store open() {
        return Room.databaseBuilder(ApplicationLoader.applicationContext, RemovedDatabase.class, NAME)
                // The first look at a chat happens on the UI thread
                .allowMainThreadQueries()
                .build()
                .dao();
    }
}
