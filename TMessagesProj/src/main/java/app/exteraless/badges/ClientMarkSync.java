package app.exteraless.badges;

import android.content.SharedPreferences;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;

import java.util.Arrays;
import java.util.HashSet;
import java.util.concurrent.TimeUnit;

import app.exteraless.OpenExteraConfig;
import app.exteraless.orbit.Orbit;
import app.exteraless.orbit.OrbitClientMark;
import app.exteraless.orbit.OrbitConnections;
import app.exteraless.orbit.OrbitFeatures;

/** Keeps the client mark of every account connected to Orbit in line with the switch in settings. */
public final class ClientMarkSync {

    private static final long RENEW_INTERVAL = TimeUnit.HOURS.toMillis(24);
    private static final long RETRY_INTERVAL = TimeUnit.MINUTES.toMillis(5);
    private static final String PREFS_NAME = "mauve_client_mark";
    /** When the mark was last sent. Present as long as the server may still show it. */
    private static final String KEY_SENT = "sent_";

    // UI thread only
    private static final boolean[] running = new boolean[UserConfig.MAX_ACCOUNT_COUNT];
    private static final long[] failedAt = new long[UserConfig.MAX_ACCOUNT_COUNT];
    /** Accounts whose connection is being ended. */
    private static final HashSet<Long> paused = new HashSet<>();
    /** Requests that started before a pause: their answer says nothing about the mark anymore. */
    private static final boolean[] outdated = new boolean[UserConfig.MAX_ACCOUNT_COUNT];
    private static boolean observing;

    private ClientMarkSync() {
    }

    public static boolean isAvailable() {
        return Orbit.hasModule(Orbit.MODULE_CLIENTS) && OrbitFeatures.isEnabled(OrbitFeatures.CLIENT_MARK);
    }

    /** Whether the server may show the mark of this account right now. */
    public static boolean isShown(long userId) {
        return prefs().contains(KEY_SENT + userId);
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
        Arrays.fill(failedAt, 0);
        checkAll();
    }

    /** Sends nothing for the account until {@link #resume}. A new request could put the mark back after it was hidden. */
    public static void pause(long userId) {
        paused.add(userId);
    }

    /** Whether or not the connection ended, the mark may be gone now. An account that is still connected shows it again. */
    public static void resume(long userId) {
        paused.remove(userId);
        if (OrbitConnections.get().isConnected(userId)) {
            // Due at once, and a mark that still has to be hidden isn't forgotten
            if (prefs().contains(KEY_SENT + userId)) {
                prefs().edit().putLong(KEY_SENT + userId, 0).apply();
            }
        } else {
            prefs().edit().remove(KEY_SENT + userId).apply();
        }
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            if (UserConfig.getInstance(account).getClientUserId() == userId) {
                failedAt[account] = 0;
                outdated[account] = running[account];
                check(account);
            }
        }
        ExtraBadgesController.invalidate(userId);
    }

    private static void check(int account) {
        UserConfig config = UserConfig.getInstance(account);
        long userId = config.getClientUserId();
        if (!isAvailable() || !config.isClientActivated() || userId == 0 || running[account]
                || paused.contains(userId) || !OrbitConnections.get().isConnected(userId)) {
            return;
        }
        long now = System.currentTimeMillis();
        boolean show = OpenExteraConfig.showClientMark.Bool();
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
        if (outdated[account]) {
            outdated[account] = false;
            check(account);
            return;
        }
        if (success) {
            SharedPreferences.Editor editor = prefs().edit();
            if (show) {
                editor.putLong(KEY_SENT + userId, System.currentTimeMillis());
            } else {
                editor.remove(KEY_SENT + userId);
            }
            editor.apply();
            if (!show) {
                Orbit.notifyStateChanged();
            }
            failedAt[account] = 0;
            ExtraBadgesController.invalidate(userId);
        } else {
            failedAt[account] = System.currentTimeMillis();
        }
        if (OpenExteraConfig.showClientMark.Bool() != show) {
            // The switch moved while the request was on its way
            failedAt[account] = 0;
            check(account);
        }
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, 0);
    }
}
