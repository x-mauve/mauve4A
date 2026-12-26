package app.exteraless.aether;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Database;
import androidx.room.Entity;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.PrimaryKey;
import androidx.room.Query;
import androidx.room.RoomDatabase;
import androidx.room.Transaction;

import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;

@Database(entities = {AetherDatabase.MessageRow.class, AetherDatabase.RangeRow.class, AetherDatabase.SyncRow.class}, version = 1)
abstract class AetherDatabase extends RoomDatabase {

    static final String NAME = "mauve-aether";

    @Entity(tableName = "deleted_message", primaryKeys = {"userId", "peer", "messageId"})
    static class MessageRow {
        public long userId;
        public long peer;
        public int messageId;
        public long fromId;
        public boolean out;
        public long date;
        public long editDate;
        public long deletedAt;
        @NonNull
        public String text = "";
        /** JSON, as the server sent them. */
        @NonNull
        public String entities = "";
        public int replyToMessageId;
        /** Tells a forward from nobody known from no forward. */
        public boolean forwarded;
        public long forwardFromId;
        @Nullable
        public String forwardFromName;
        public long forwardDate;
        @Nullable
        public String mediaType;
        @NonNull
        public String groupedId = "";
        public boolean hasHistory;

        /** @param peer the chat it was asked for, the same one its range is covered in */
        static MessageRow of(long userId, long peer, AetherMessage message) {
            MessageRow row = new MessageRow();
            row.userId = userId;
            row.peer = peer;
            row.messageId = message.messageId;
            row.fromId = message.from;
            row.out = message.out;
            row.date = message.date;
            row.editDate = message.editDate;
            row.deletedAt = message.deletedAt;
            row.text = message.text;
            row.entities = AetherMessage.toJson(message.entities).toString();
            row.replyToMessageId = message.replyToMessageId;
            if (message.forward != null) {
                row.forwarded = true;
                row.forwardFromId = message.forward.fromId;
                row.forwardFromName = message.forward.fromName;
                row.forwardDate = message.forward.date;
            }
            row.mediaType = message.mediaType;
            row.groupedId = message.groupedId;
            row.hasHistory = message.hasHistory;
            return row;
        }

        AetherMessage toMessage() {
            AetherMessage message = new AetherMessage();
            message.peer = peer;
            message.messageId = messageId;
            message.from = fromId;
            message.out = out;
            message.date = date;
            message.editDate = editDate;
            message.deletedAt = deletedAt;
            message.text = text;
            message.entities = AetherMessage.parseEntities(JsonParser.parseString(entities).getAsJsonArray());
            message.replyToMessageId = replyToMessageId;
            if (forwarded) {
                message.forward = new AetherMessage.Forward();
                message.forward.fromId = forwardFromId;
                message.forward.fromName = forwardFromName;
                message.forward.date = forwardDate;
            }
            message.mediaType = mediaType;
            message.groupedId = groupedId;
            message.hasHistory = hasHistory;
            return message;
        }
    }

    @Entity(tableName = "covered_range", primaryKeys = {"userId", "peer", "minId"})
    static class RangeRow {
        public long userId;
        public long peer;
        public int minId;
        public int maxId;
        public int epoch;
    }

    /** Where the feed of an account stands. */
    @Entity(tableName = "sync_state")
    static class SyncRow {
        @PrimaryKey
        public long userId;
        @Nullable
        public String deviceId;
        @Nullable
        public String cursor;
        public int epoch;
        public long lastSuccessAt;
        public boolean firstPassDone;
    }

    @androidx.room.Dao
    abstract static class Dao {

        @Query("SELECT * FROM deleted_message WHERE userId = :userId AND peer = :peer"
                + " AND messageId BETWEEN :minId AND :maxId ORDER BY messageId")
        abstract List<MessageRow> messages(long userId, long peer, int minId, int maxId);

        @Query("SELECT * FROM deleted_message WHERE userId = :userId AND peer = :peer ORDER BY messageId DESC LIMIT :limit")
        abstract List<MessageRow> newest(long userId, long peer, int limit);

        @Query("SELECT * FROM deleted_message WHERE userId = :userId AND peer = :peer"
                + " AND messageId < :beforeId ORDER BY messageId DESC LIMIT :limit")
        abstract List<MessageRow> older(long userId, long peer, int beforeId, int limit);

        @Query("SELECT * FROM deleted_message WHERE userId = :userId AND peer = :peer AND messageId = :messageId")
        abstract MessageRow message(long userId, long peer, int messageId);

        /** An account without a row yet is in the first epoch, 0. */
        @Query("SELECT COALESCE(MAX(epoch), 0) FROM sync_state WHERE userId = :userId")
        abstract int epoch(long userId);

        @Query("SELECT * FROM sync_state WHERE userId = :userId")
        abstract SyncRow syncState(long userId);

        @Query("SELECT COUNT(*) FROM deleted_message WHERE userId = :userId")
        abstract int count(long userId);

        @Query("SELECT * FROM covered_range WHERE userId = :userId AND peer = :peer AND epoch = :epoch ORDER BY minId")
        abstract List<RangeRow> rangeRows(long userId, long peer, int epoch);

        @Insert(onConflict = OnConflictStrategy.REPLACE)
        abstract void insertMessages(List<MessageRow> rows);

        @Insert(onConflict = OnConflictStrategy.REPLACE)
        abstract void insertRanges(List<RangeRow> rows);

        @Insert(onConflict = OnConflictStrategy.REPLACE)
        abstract void insertSyncState(SyncRow row);

        @Query("DELETE FROM covered_range WHERE userId = :userId AND peer = :peer")
        abstract void deleteRanges(long userId, long peer);

        @Query("DELETE FROM deleted_message WHERE userId = :userId")
        abstract void deleteMessages(long userId);

        @Query("DELETE FROM covered_range WHERE userId = :userId")
        abstract void deleteRanges(long userId);

        @Query("DELETE FROM sync_state WHERE userId = :userId")
        abstract void deleteSyncState(long userId);

        @Transaction
        List<AetherRanges.Range> covered(long userId, long peer) {
            List<AetherRanges.Range> covered = new ArrayList<>();
            for (RangeRow row : rangeRows(userId, peer, epoch(userId))) {
                covered.add(new AetherRanges.Range(row.minId, row.maxId));
            }
            return covered;
        }

        @Transaction
        void saveWindow(long userId, long peer, AetherRanges.Range answered, List<MessageRow> messages, int epoch) {
            insertMessages(messages);
            if (epoch != epoch(userId)) {
                return;
            }
            List<RangeRow> rows = new ArrayList<>();
            for (AetherRanges.Range range : AetherRanges.add(covered(userId, peer), answered)) {
                RangeRow row = new RangeRow();
                row.userId = userId;
                row.peer = peer;
                row.minId = range.min;
                row.maxId = range.max;
                row.epoch = epoch;
                rows.add(row);
            }
            // Merging moves the lower ends, which are part of the key. Ranges of older epochs go too
            deleteRanges(userId, peer);
            insertRanges(rows);
        }

        @Transaction
        void saveFeed(List<MessageRow> messages, SyncRow state) {
            insertMessages(messages);
            insertSyncState(state);
        }

        @Transaction
        void clear(long userId) {
            SyncRow state = new SyncRow();
            state.userId = userId;
            state.epoch = epoch(userId);
            deleteMessages(userId);
            deleteRanges(userId);
            insertSyncState(state);
        }

        @Transaction
        void deleteAccount(long userId) {
            deleteMessages(userId);
            deleteRanges(userId);
            deleteSyncState(userId);
        }

        /** Without the messages that have nothing to show, see {@link AetherMessage#isEmpty}. */
        @Query("SELECT peer, messageId, date FROM deleted_message WHERE userId = :userId AND (text != '' OR mediaType IS NOT NULL)")
        abstract List<KeyRow> keys(long userId);
    }

    /** A message without its content. */
    static class KeyRow {
        public long peer;
        public int messageId;
        public long date;
    }

    abstract Dao dao();
}
