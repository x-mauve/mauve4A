package app.exteraless.backup;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.JsonObject;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.LaunchActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import app.exteraless.badges.ClientMarkSync;
import app.exteraless.orbit.Orbit;
import app.exteraless.orbit.OrbitAccounts;
import app.exteraless.orbit.OrbitBackup;
import app.exteraless.orbit.OrbitBackup.Status;
import app.exteraless.orbit.OrbitConnections;
import app.exteraless.orbit.OrbitFeatures;
import tw.nekomimi.nekogram.helpers.PasscodeHelper;

/**
 * Cloud backup of the settings on Mauve Orbit.
 *
 * A device backs up to one account. The same account on several devices shares one
 * copy. Call from the UI thread; callbacks come back on it too.
 */
public final class CloudBackup {

    /** Follows every change of mauve's settings, see NekoConfig. */
    public static final SharedPreferences.OnSharedPreferenceChangeListener listener =
            (preferences, key) -> AndroidUtilities.runOnUIThread(() -> onSettingChanged(key));

    private static final long QUIET_PERIOD = TimeUnit.SECONDS.toMillis(60);
    private static final String PREFS_NAME = "mauve_cloud_backup";
    private static final String KEY_AUTO_SYNC = "auto_sync";
    private static final String KEY_ACCOUNT = "account";
    /** Local changes that never made it to the cloud, e.g. because the app was closed. */
    private static final String KEY_PENDING = "pending";
    /** The person asked to save from this device, and the copy in the cloud isn't its own yet. */
    private static final String KEY_CLAIMING = "claiming";
    private static final String KEY_REVISION = "revision_";
    private static final String KEY_SYNCED = "synced_";
    /** Who made the copy this device wrote or restored last. */
    private static final String KEY_DEVICE = "device_";
    /** When a setting that belongs in the cloud last changed on this device. */
    private static final String KEY_CHANGED = "changed";
    /** Tells an upload whose answer was lost from a copy made elsewhere. */
    private static final String KEY_HASH = "hash_";
    /** The device that made auto-sync turn off, empty when unknown. Kept until somebody can see the notice. */
    private static final String KEY_MOVED_TO = "moved_to";

    // One operation at a time, or two uploads would conflict with each other
    private static final Object operationLock = new Object();
    private static final Runnable autoSyncRunnable = CloudBackup::autoSync;
    // The switch and the reason to turn it off are read on one thread and written on another
    private static final Object autoSyncLock = new Object();
    private static boolean warned;
    // An upload clears KEY_PENDING only when no change came after it began. Guards both
    private static final Object pendingLock = new Object();
    private static int changes;

    private CloudBackup() {
    }

    public static boolean isAvailable() {
        return Orbit.hasModule(Orbit.MODULE_BACKUP) && OrbitFeatures.isEnabled(OrbitFeatures.BACKUP);
    }

    // ---- Backup account ----

    /** Connected accounts to choose from, the first one that logged in on this device goes first. Hidden ones stay hidden. */
    public static List<Integer> accounts() {
        ArrayList<Integer> result = new ArrayList<>();
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            UserConfig config = UserConfig.getInstance(account);
            if (config.isClientActivated() && !PasscodeHelper.isAccountHidden(account)
                    && OrbitConnections.get().isConnected(config.getClientUserId())) {
                result.add(account);
            }
        }
        Collections.sort(result, (a, b) -> Integer.compare(UserConfig.getInstance(a).loginTime, UserConfig.getInstance(b).loginTime));
        return result;
    }

    /** The account that holds the backup, or -1 when none is connected. Moves on to the next one when the chosen account is gone. */
    public static int account() {
        List<Integer> accounts = accounts();
        long chosen = prefs().getLong(KEY_ACCOUNT, 0);
        for (int account : accounts) {
            if (UserConfig.getInstance(account).getClientUserId() == chosen) {
                return account;
            }
        }
        if (accounts.isEmpty()) {
            return -1;
        }
        int account = accounts.get(0);
        setAccount(account);
        return account;
    }

    public static void setAccount(int account) {
        prefs().edit().putLong(KEY_ACCOUNT, UserConfig.getInstance(account).getClientUserId()).remove(KEY_CLAIMING).apply();
        Orbit.notifyStateChanged();
    }

    private static boolean isBackupAccount(long userId) {
        int account = account();
        return account >= 0 && UserConfig.getInstance(account).getClientUserId() == userId;
    }

    // ---- State ----

    public static boolean isAutoSync() {
        if (!prefs().contains(KEY_AUTO_SYNC)) {
            // Whoever synced with the old cloud goes on syncing, starting with a full upload
            boolean wasOn = ApplicationLoader.applicationContext
                    .getSharedPreferences("nekocloud", Context.MODE_PRIVATE).getBoolean("auto_sync", false);
            prefs().edit().putBoolean(KEY_AUTO_SYNC, wasOn).putBoolean(KEY_PENDING, wasOn).apply();
        }
        return prefs().getBoolean(KEY_AUTO_SYNC, false);
    }

    /** Turning it on asks to save from this device, turning it off takes that back. */
    public static void setAutoSync(boolean value) {
        SharedPreferences.Editor editor = prefs().edit().putBoolean(KEY_AUTO_SYNC, value)
                .putBoolean(KEY_CLAIMING, value).remove(KEY_MOVED_TO);
        if (value) {
            // A restore restarts the app before the upload
            editor.putBoolean(KEY_PENDING, true);
        }
        synchronized (autoSyncLock) {
            editor.apply();
        }
        if (!value) {
            AndroidUtilities.cancelRunOnUIThread(autoSyncRunnable);
        }
        Orbit.notifyStateChanged();
    }

    /** Whether the person asked to save from this device: a copy from elsewhere is a question then, not a reason to stop. */
    public static boolean isClaiming() {
        return prefs().getBoolean(KEY_CLAIMING, false);
    }

    /** When the copy this device wrote or restored last was made, 0 for none. */
    public static long lastSynced() {
        int account = account();
        return account < 0 ? 0 : prefs().getLong(KEY_SYNCED + UserConfig.getInstance(account).getClientUserId(), 0);
    }

    /** Model of the device that made that copy, null when unknown. */
    public static String lastDevice() {
        int account = account();
        return account < 0 ? null : prefs().getString(KEY_DEVICE + UserConfig.getInstance(account).getClientUserId(), null);
    }

    /** When the settings on this device last changed, 0 when unknown. */
    public static long lastChanged() {
        return prefs().getLong(KEY_CHANGED, 0);
    }

    // ---- Operations ----

    private interface Operation {
        OrbitBackup.Result run(OrbitBackup backup, long userId);
    }

    public static void check(Utilities.Callback<OrbitBackup.Result> callback) {
        run(false, (backup, userId) -> {
            OrbitBackup.Result result = backup.check(memory(userId));
            if (result.own) {
                stopClaiming();
            } else {
                stopIfMoved(userId, result);
            }
            return result;
        }, callback);
    }

    /** Looks at the copy of any connected account, which may be an old one from the time it held the backup. */
    public static void describe(int account, Utilities.Callback<OrbitBackup.Result> callback) {
        run(account, false, (backup, userId) -> backup.meta(), callback);
    }

    /** @param replace the user agreed to replace a copy made by another device */
    public static void upload(boolean replace, Utilities.Callback<OrbitBackup.Result> callback) {
        upload(replace, false, callback);
    }

    private static void upload(boolean replace, boolean background, Utilities.Callback<OrbitBackup.Result> callback) {
        AndroidUtilities.cancelRunOnUIThread(autoSyncRunnable);
        run(background, (backup, userId) -> {
            if (background && !isAutoSync()) {
                // Turned off while the upload was waiting, maybe because the copy was deleted
                return null;
            }
            // Nothing is cleared before the answer, or closing the app meanwhile would lose the changes
            int before = countChanges();
            OrbitBackup.Result result = backup.save(CloudSettings.collect(), CloudSettings.knownKeys(), memory(userId), replace);
            if (result.status == Status.OK) {
                remember(userId, result);
                clearPending(before);
            } else {
                markPending();
                if (background) {
                    stopIfMoved(userId, result);
                } else if (result.status == Status.FOREIGN) {
                    prefs().edit().putBoolean(KEY_CLAIMING, true).apply();
                    Orbit.notifyStateChanged();
                }
            }
            return result;
        }, callback);
    }

    /** Replaces the local settings. The app has to restart after a success. */
    public static void restore(Utilities.Callback<OrbitBackup.Result> callback) {
        AndroidUtilities.cancelRunOnUIThread(autoSyncRunnable);
        run(false, (backup, userId) -> {
            OrbitBackup.Result result = backup.load();
            if (result.status == Status.OK) {
                try {
                    CloudSettings.apply(result.settings);
                    remember(userId, result);
                    if (isAutoSync()) {
                        // Written once more under this device's name, so the one that saved before notices
                        prefs().edit().putBoolean(KEY_PENDING, true).commit();
                    }
                } catch (Exception e) {
                    FileLog.e(e);
                    return null;
                }
            }
            return result;
        }, callback);
    }

    /** Also turns auto-sync off, or the next change of a setting would bring the copy back. */
    public static void delete(Utilities.Callback<OrbitBackup.Result> callback) {
        AndroidUtilities.cancelRunOnUIThread(autoSyncRunnable);
        run(false, (backup, userId) -> {
            OrbitBackup.Result result = backup.delete();
            if (result.status == Status.EMPTY) {
                forget(userId);
                setAutoSync(false);
            }
            return result;
        }, callback);
    }

    private static void run(boolean background, Operation operation, Utilities.Callback<OrbitBackup.Result> callback) {
        run(account(), background, operation, callback);
    }

    /** Calls back with null when something went wrong outside of Orbit. */
    private static void run(int account, boolean background, Operation operation, Utilities.Callback<OrbitBackup.Result> callback) {
        if (account < 0 || !isAvailable()) {
            callback.run(null);
            return;
        }
        long userId = UserConfig.getInstance(account).getClientUserId();
        Orbit.execute(() -> {
            OrbitBackup.Result result = null;
            try {
                synchronized (operationLock) {
                    result = operation.run(OrbitBackup.forAccount(account, userId, background), userId);
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
            if (result != null && result.status == Status.FAILED) {
                FileLog.e("orbit: backup failed: " + result.error);
            }
            OrbitBackup.Result finalResult = result;
            AndroidUtilities.runOnUIThread(() -> callback.run(finalResult));
        });
    }

    private static OrbitBackup.Memory memory(long userId) {
        return new OrbitBackup.Memory() {
            @Override
            public long revision() {
                return prefs().getLong(KEY_REVISION + userId, 0);
            }

            @Override
            public String sentHash() {
                return prefs().getString(KEY_HASH + userId, null);
            }

            @Override
            public void onRecognized(OrbitBackup.Result copy) {
                remember(userId, copy);
            }

            @Override
            public void onSending(String hash) {
                prefs().edit().putString(KEY_HASH + userId, hash).commit();
            }
        };
    }

    private static void remember(long userId, OrbitBackup.Result copy) {
        prefs().edit()
                .putLong(KEY_REVISION + userId, copy.revision)
                .putLong(KEY_SYNCED + userId, copy.updatedAt > 0 ? copy.updatedAt : System.currentTimeMillis())
                .putString(KEY_DEVICE + userId, copy.deviceName)
                .remove(KEY_CLAIMING)
                .commit();
        Orbit.notifyStateChanged();
    }

    private static void forget(long userId) {
        prefs().edit().remove(KEY_REVISION + userId).remove(KEY_SYNCED + userId)
                .remove(KEY_HASH + userId).remove(KEY_DEVICE + userId).apply();
        Orbit.notifyStateChanged();
    }

    private static void stopClaiming() {
        if (isClaiming()) {
            prefs().edit().remove(KEY_CLAIMING).apply();
            Orbit.notifyStateChanged();
        }
    }

    /**
     * Turns auto-sync off when another device has updated the copy. Decided on the thread of the operation:
     * by the time the UI thread hears of the answer, a later upload may have made the copy this device's own.
     */
    private static void stopIfMoved(long userId, OrbitBackup.Result copy) {
        synchronized (autoSyncLock) {
            if (!copy.ownerKnown || prefs().getLong(KEY_ACCOUNT, 0) != userId
                    || !BackupLead.stopsHere(isAutoSync(), isClaiming(), copy.status, copy.own)) {
                return;
            }
            prefs().edit().putBoolean(KEY_AUTO_SYNC, false)
                    .putString(KEY_MOVED_TO, copy.deviceName != null ? copy.deviceName : "").apply();
        }
        Orbit.notifyStateChanged();
        AndroidUtilities.runOnUIThread(() -> {
            AndroidUtilities.cancelRunOnUIThread(autoSyncRunnable);
            if (!ApplicationLoader.mainInterfacePaused) {
                showMovedNotice();
            }
        });
    }

    private static void showMovedNotice() {
        String device = prefs().getString(KEY_MOVED_TO, null);
        if (device == null || SharedConfig.appLocked || !BulletinFactory.canShowBulletin(LaunchActivity.getSafeLastFragment())) {
            return;
        }
        prefs().edit().remove(KEY_MOVED_TO).apply();
        BulletinFactory.global().createSimpleBulletin(R.raw.info, LocaleController.getString(R.string.OEOrbitAutoSaveOff),
                device.isEmpty() ? LocaleController.getString(R.string.OEOrbitMovedElsewhere)
                        : LocaleController.formatString(R.string.OEOrbitMovedTo, device)).show();
    }

    /** Deletes everything Orbit holds about an account and ends its connection. */
    public static void eraseAccountData(int account, Utilities.Callback<Boolean> callback) {
        long userId = UserConfig.getInstance(account).getClientUserId();
        endConnection(userId, () -> OrbitAccounts.eraseData(account, userId), success -> {
            if (success) {
                forget(userId);
            }
            callback.run(success);
        });
    }

    /** Ends the connection of an account and leaves its backup in Orbit. */
    public static void disconnectAccount(int account, Utilities.Callback<Boolean> callback) {
        long userId = UserConfig.getInstance(account).getClientUserId();
        endConnection(userId, () -> OrbitAccounts.disconnect(account, userId), callback);
    }

    private interface Request {
        boolean send();
    }

    /** Waits for a running upload, which would otherwise outlive the connection. */
    private static void endConnection(long userId, Request request, Utilities.Callback<Boolean> callback) {
        // Once the connection is gone, account() already answers with another one
        boolean holdsBackup = isBackupAccount(userId);
        ClientMarkSync.pause(userId);
        Orbit.execute(() -> {
            boolean result = false;
            try {
                synchronized (operationLock) {
                    result = request.send();
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
            boolean success = result;
            AndroidUtilities.runOnUIThread(() -> {
                if (success && holdsBackup) {
                    setAutoSync(false);
                }
                ClientMarkSync.resume(userId);
                callback.run(success);
            });
        });
    }

    // ---- Auto-sync ----

    /** Call when the app comes to the foreground. */
    public static void onResume() {
        showMovedNotice();
        if (isAutoSync() && prefs().getBoolean(KEY_PENDING, false)) {
            schedule();
        }
    }

    private static void onSettingChanged(String key) {
        if (!CloudSettings.isSynced(key)) {
            return;
        }
        // Also without auto-sync: whoever chooses between two copies wants to know how old this one is
        prefs().edit().putLong(KEY_CHANGED, System.currentTimeMillis()).apply();
        if (isAutoSync()) {
            markPending();
            schedule();
        }
    }

    private static void markPending() {
        synchronized (pendingLock) {
            changes++;
            prefs().edit().putBoolean(KEY_PENDING, true).apply();
        }
    }

    private static int countChanges() {
        synchronized (pendingLock) {
            return changes;
        }
    }

    private static void clearPending(int before) {
        synchronized (pendingLock) {
            if (changes == before) {
                prefs().edit().putBoolean(KEY_PENDING, false).apply();
            }
        }
    }

    private static void schedule() {
        AndroidUtilities.cancelRunOnUIThread(autoSyncRunnable);
        AndroidUtilities.runOnUIThread(autoSyncRunnable, QUIET_PERIOD);
    }

    private static void autoSync() {
        if (!isAutoSync() || !isAvailable()) {
            return;
        }
        upload(false, true, result -> {
            // The rest goes away by itself: the next change or app start tries again
            if (result == null || warned) {
                return;
            }
            // Without a claim auto-sync has just turned off and said so itself
            int text = result.status == Status.FOREIGN && isClaiming() ? R.string.OECloudAutoSyncForeign
                    : result.status == Status.NEWER_FORMAT ? R.string.OECloudNewerFormat
                    : result.status == Status.TOO_LARGE ? R.string.OECloudTooLarge : 0;
            if (text != 0) {
                warned = true;
                BulletinFactory.global().createSimpleBulletin(R.raw.error,
                        LocaleController.getString(R.string.CloudConfigSyncFailed), LocaleController.getString(text)).show();
            }
        });
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
