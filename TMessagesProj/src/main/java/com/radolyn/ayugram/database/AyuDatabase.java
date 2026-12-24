/*
 * This is the source code of AyuGram for Android.
 *
 * We do not and cannot prevent the use of our code,
 * but be respectful and credit the original author.
 *
 * Copyright @Radolyn, 2023
 */

package com.radolyn.ayugram.database;

import androidx.room.Database;
import androidx.room.RoomDatabase;

import com.radolyn.ayugram.database.dao.LastSeenDao;
import com.radolyn.ayugram.database.dao.SpyDao;
import com.radolyn.ayugram.database.dao.DeletedDialogDao;
import com.radolyn.ayugram.database.entities.LastSeenEntity;
import com.radolyn.ayugram.database.entities.SpyMessageRead;
import com.radolyn.ayugram.database.entities.SpyMessageContentsRead;
import com.radolyn.ayugram.database.entities.DeletedDialog;

@Database(entities = {
        LastSeenEntity.class,
        SpyMessageRead.class,
        SpyMessageContentsRead.class,
        DeletedDialog.class
}, version = AyuDatabase.VERSION)
public abstract class AyuDatabase extends RoomDatabase {
    public static final int VERSION = 28;

    public abstract LastSeenDao lastSeenDao();

    public abstract SpyDao spyDao();

    public abstract DeletedDialogDao deletedDialogDao();
}
