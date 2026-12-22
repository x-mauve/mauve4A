package app.exteraless.badges;

import android.content.SharedPreferences;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;

import java.util.concurrent.TimeUnit;

import app.exteraless.OpenExteraConfig;
import app.exteraless.orbit.Orbit;
import app.exteraless.orbit.OrbitClientMark;
import app.exteraless.orbit.OrbitFeatures;

/** Keeps the client mark of every logged-in account in line with the switch in settings. */
public final class ClientMarkSync {

    private static final long RENEW_INTERVAL = TimeUnit.HOURS.toMillis(24);
    private static final long RETRY_INTERVAL = TimeUnit.MINUTES.toMillis(5);
    private static final String PREFS_NAME = "mauve_client_mark";
    /** When the mark was last sent. Present as long as the server may still show it. */
    private static final String KEY_SENT = "sent_";
    /** Accounts that erased their Orbit data. The mark stays off for them until the switch is used again. */
    private static final String KEY_ERASED = "erased_";

    // UI thread only
    private static final boolean[] running = new boolean[UserConfig.MAX_ACCOUNT_COUNT];
    private static final long[] failedAt = new long[UserConfig.MAX_ACCOUNT_COUNT];
    private static boolean observing;

    private ClientMarkSync() {
    }

    public static boolean isAvailable() {
        return Orbit.hasModule(Orbit.MODULE_CLIENTS) && OrbitFeatures.isEnabled(OrbitFeatures.CLIENT_MARK);
    }

    /** Renews or hides the mark of every account when it is due. */
    public static void checkAll() {
        if (!observing) {
            observing = true;
            NotificationCenter.getGlobalInstance().addObserver((id, account, args) -> checkAll(), NotificationCenter.orbitConfigDidLoad);
        }
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            check(account);
        }
    }

    /** Applies a change of the switch right away. */
    public static void onSwitchChanged() {
        SharedPreferences.Editor editor = prefs().edit();
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            editor.remove(KEY_ERASED + UserConfig.getInstance(account).getClientUserId());
            failedAt[account] = 0;
        }
        editor.apply();
        checkAll();
    }

    /** The server just deleted everything about the account; don't put the mark back. */
    public static void onDataErased(long userId) {
        prefs().edit().remove(KEY_SENT + userId).putBoolean(KEY_ERASED + userId, true).apply();
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            UserConfig config = UserConfig.getInstance(account);
            if (config.isClientActivated() && !prefs().getBoolean(KEY_ERASED + config.getClientUserId(), false)) {
                ExtraBadgesController.invalidate(userId);
                return;
            }
        }
        // No account shows the mark anymore, so the switch shouldn't claim otherwise
        OpenExteraConfig.showClientMark.setConfigBool(false);
        ExtraBadgesController.invalidate(userId);
    }

    private static boolean isWanted(long userId) {
        return OpenExteraConfig.showClientMark.Bool() && !prefs().getBoolean(KEY_ERASED + userId, false);
    }

    private static void check(int account) {
        UserConfig config = UserConfig.getInstance(account);
        long userId = config.getClientUserId();
        if (!isAvailable() || !config.isClientActivated() || userId == 0 || running[account]) {
            return;
        }
        long now = System.currentTimeMillis();
        boolean show = isWanted(userId);
        long sinceSent = now - prefs().getLong(KEY_SENT + userId, 0);
        boolean due = show ? sinceSent < 0 || sinceSent >= RENEW_INTERVAL : prefs().contains(KEY_SENT + userId);
        if (!due || Math.abs(now - failedAt[account]) < RETRY_INTERVAL) {
            return;
        }
        running[account] = true;
        if (show) {
            // Remembered before the request: it may reach the server even if the answer is lost
            prefs().edit().putLong(KEY_SENT + userId, prefs().getLong(KEY_SENT + userId, 0)).apply();
        }
        Orbit.execute(() -> {
            boolean success = OrbitClientMark.send(account, userId, show);
            AndroidUtilities.runOnUIThread(() -> onSent(account, userId, show, success));
        });
    }

    private static void onSent(int account, long userId, boolean show, boolean success) {
        running[account] = false;
        if (success) {
            SharedPreferences.Editor editor = prefs().edit();
            if (show && !prefs().getBoolean(KEY_ERASED + userId, false)) {
                editor.putLong(KEY_SENT + userId, System.currentTimeMillis());
            } else {
                editor.remove(KEY_SENT + userId);
            }
            editor.apply();
            failedAt[account] = 0;
            ExtraBadgesController.invalidate(userId);
        } else {
            failedAt[account] = System.currentTimeMillis();
        }
        if (isWanted(userId) != show) {
            // The switch moved while the request was on its way
            failedAt[account] = 0;
            check(account);
        }
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, 0);
    }
}
