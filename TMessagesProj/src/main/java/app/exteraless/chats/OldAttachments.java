package app.exteraless.chats;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Environment;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;

import java.io.File;
import java.io.IOException;

import tw.nekomimi.nekogram.NekoConfig;

/** Erases the files the old local saving left in Downloads, once. */
public final class OldAttachments {

    private static final String PREFERENCES = "mauve_old_attachments";
    private static final String KEY_ERASED = "erased";
    private static final String FOLDER = "Saved Attachments";

    private static boolean started;

    private OldAttachments() {
    }

    /** Any thread. Without access to the storage the next start tries again. */
    public static void eraseOnce() {
        synchronized (OldAttachments.class) {
            if (started || !hasStorageAccess()) {
                return;
            }
            started = true;
        }
        Utilities.globalQueue.postRunnable(() -> {
            final SharedPreferences preferences = ApplicationLoader.applicationContext
                    .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
            if (preferences.getBoolean(KEY_ERASED, false)) {
                return;
            }
            final File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (erase(new File(new File(downloads, NekoConfig.customSavePath.String()), FOLDER))) {
                preferences.edit().putBoolean(KEY_ERASED, true).apply();
            } else {
                FileLog.d("old attachments are not erased yet");
            }
        });
    }

    /** Without the permission Android 10 and older report the folder as missing. */
    private static boolean hasStorageAccess() {
        if (!Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) {
            return false;
        }
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                || ApplicationLoader.applicationContext.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** True when the folder is gone. */
    static boolean erase(File folder) {
        final boolean link = isLink(folder);
        if (!link && !folder.exists()) {
            return true;
        }
        // Only the link itself goes: what it leads to may belong to the person
        if (!link && folder.isDirectory()) {
            final File[] files = folder.listFiles();
            if (files != null) {
                for (File file : files) {
                    erase(file);
                }
            }
        }
        return folder.delete();
    }

    private static boolean isLink(File file) {
        try {
            final File parent = file.getAbsoluteFile().getParentFile();
            if (parent == null) {
                return false;
            }
            final File resolved = new File(parent.getCanonicalFile(), file.getName());
            return !resolved.getCanonicalFile().equals(resolved.getAbsoluteFile());
        } catch (IOException e) {
            return true;
        }
    }
}
