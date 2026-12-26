/*
 * This is the source code of AyuGram for Android.
 *
 * We do not and cannot prevent the use of our code,
 * but be respectful and credit the original author.
 *
 * Copyright @Radolyn, 2023
 */

package com.radolyn.ayugram.database;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;

import androidx.room.Room;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.radolyn.ayugram.AyuConstants;
import com.radolyn.ayugram.database.dao.DeletedDialogDao;
import com.radolyn.ayugram.database.dao.LastSeenDao;
import com.radolyn.ayugram.database.dao.SpyDao;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

public class AyuData {
    private static final String PREFERENCES = "mauve_ayu_data";
    private static final String KEY_COMPACTED = "compacted";

    private static AyuDatabase database;
    private static LastSeenDao lastSeenDao;
    private static SpyDao spyDao;
    private static DeletedDialogDao deletedDialogDao;

    private static final Migration MIGRATION_21_22 = new Migration(21, 22) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("CREATE INDEX IF NOT EXISTS index_deletedmessage_userId_dialogId_messageId ON deletedmessage(userId, dialogId, messageId)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_deletedmessage_userId_dialogId_topicId_messageId ON deletedmessage(userId, dialogId, topicId, messageId)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_deletedmessage_userId_dialogId_replyMessageId_messageId ON deletedmessage(userId, dialogId, replyMessageId, messageId)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_deletedmessage_userId_dialogId_groupedId_messageId ON deletedmessage(userId, dialogId, groupedId, messageId)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_deletedmessage_dialogId ON deletedmessage(dialogId)");

            database.execSQL("CREATE INDEX IF NOT EXISTS index_editedmessage_userId_dialogId_messageId_entityCreateDate ON editedmessage(userId, dialogId, messageId, entityCreateDate)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_editedmessage_userId_entityCreateDate ON editedmessage(userId, entityCreateDate)");
            database.execSQL("CREATE INDEX IF NOT EXISTS index_editedmessage_dialogId_messageId ON editedmessage(dialogId, messageId)");

            database.execSQL("CREATE INDEX IF NOT EXISTS index_deletedmessagereaction_deletedMessageId ON deletedmessagereaction(deletedMessageId)");
        }
    };

    private static final Migration MIGRATION_22_23 = new Migration(22, 23) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE DeletedMessage ADD COLUMN replyQuote INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE DeletedMessage ADD COLUMN replyQuoteText TEXT");
            database.execSQL("ALTER TABLE DeletedMessage ADD COLUMN replyQuoteEntities BLOB");
            database.execSQL("ALTER TABLE DeletedMessage ADD COLUMN replyFromSerialized BLOB");

            database.execSQL("ALTER TABLE EditedMessage ADD COLUMN replyQuote INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE EditedMessage ADD COLUMN replyQuoteText TEXT");
            database.execSQL("ALTER TABLE EditedMessage ADD COLUMN replyQuoteEntities BLOB");
            database.execSQL("ALTER TABLE EditedMessage ADD COLUMN replyFromSerialized BLOB");
        }
    };

    private static final Migration MIGRATION_23_24 = new Migration(23, 24) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE DeletedMessage ADD COLUMN replyMarkupSerialized BLOB");
            database.execSQL("ALTER TABLE EditedMessage ADD COLUMN replyMarkupSerialized BLOB");
        }
    };

    private static final Migration MIGRATION_24_25 = new Migration(24, 25) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE DeletedMessage ADD COLUMN forwards INTEGER NOT NULL DEFAULT 0");
            database.execSQL("ALTER TABLE EditedMessage ADD COLUMN forwards INTEGER NOT NULL DEFAULT 0");
        }
    };

    private static final Migration MIGRATION_25_26 = new Migration(25, 26) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS LastSeenEntity (userId INTEGER NOT NULL, lastSeen INTEGER NOT NULL, PRIMARY KEY(userId))");
        }
    };

    private static final Migration MIGRATION_26_27 = new Migration(26, 27) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS `SpyMessageRead` (`userId` INTEGER NOT NULL, `dialogId` INTEGER NOT NULL, `messageId` INTEGER NOT NULL, `date` INTEGER NOT NULL, PRIMARY KEY(`userId`, `dialogId`, `messageId`))");
            database.execSQL("CREATE TABLE IF NOT EXISTS `SpyMessageContentsRead` (`userId` INTEGER NOT NULL, `dialogId` INTEGER NOT NULL, `messageId` INTEGER NOT NULL, `date` INTEGER NOT NULL, PRIMARY KEY(`userId`, `dialogId`, `messageId`))");
            database.execSQL("CREATE TABLE IF NOT EXISTS `DeletedDialog` (`userId` INTEGER NOT NULL, `dialogId` INTEGER NOT NULL, `folderId` INTEGER NOT NULL, `topMessage` INTEGER NOT NULL, `lastMessageDate` INTEGER NOT NULL, `entityCreateDate` INTEGER NOT NULL, PRIMARY KEY(`userId`, `dialogId`))");
        }
    };

    private static final Migration MIGRATION_27_28 = new Migration(27, 28) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            // Reactions refer to the messages, so they go first
            database.execSQL("DROP TABLE IF EXISTS `DeletedMessageReaction`");
            database.execSQL("DROP TABLE IF EXISTS `DeletedMessage`");
            database.execSQL("DROP TABLE IF EXISTS `EditedMessage`");
            // The emptied chats had only these messages to show
            database.execSQL("DELETE FROM `DeletedDialog`");
        }
    };

    static {
        create();
    }

    private static void create() {
        database = createDatabase();

        lastSeenDao = database.lastSeenDao();
        spyDao = database.spyDao();
        deletedDialogDao = database.deletedDialogDao();
    }

    private static AyuDatabase createDatabase() {
        return Room.databaseBuilder(ApplicationLoader.applicationContext, AyuDatabase.class, AyuConstants.AYU_DATABASE)
                .allowMainThreadQueries()
                .fallbackToDestructiveMigrationOnDowngrade()
                .addMigrations(MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27, MIGRATION_27_28)
                .build();
    }

    public static LastSeenDao getLastSeenDao() {
        return lastSeenDao;
    }

    public static SpyDao getSpyDao() {
        return spyDao;
    }

    public static DeletedDialogDao getDeletedDialogDao() {
        return deletedDialogDao;
    }

    /**
     * Gives back the space of the dropped tables, once. Opening the database here also runs the
     * migration for those who have last seen and read dates off, when nothing else would open it.
     * Call it off the main thread: the first use of this class sets Room up.
     */
    public static void compactOnce() {
        final Context context = ApplicationLoader.applicationContext;
        final SharedPreferences preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
        if (preferences.getBoolean(KEY_COMPACTED, false)) {
            return;
        }
        try {
            if (context.getDatabasePath(AyuConstants.AYU_DATABASE).exists()) {
                final SupportSQLiteDatabase opened = database.getOpenHelper().getWritableDatabase();
                opened.execSQL("VACUUM");
                // In WAL mode the file itself shrinks only at a checkpoint
                try (Cursor cursor = opened.query("PRAGMA wal_checkpoint(TRUNCATE)")) {
                    if (!cursor.moveToFirst() || cursor.getInt(0) != 0) {
                        return;
                    }
                }
            }
            preferences.edit().putBoolean(KEY_COMPACTED, true).apply();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }
}
