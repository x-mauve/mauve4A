package app.exteraless.keyring;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import app.exteraless.accountswitcher.AccountSwitcher;
import app.exteraless.aether.Aether;

/** The only way into Keyring for the rest of the app. */
public final class Keyring {

    private static final Keyring INSTANCE = new Keyring();

    // Nothing is stored yet: the choices last as long as the process
    private final Map<Long, KeyringMode> modes = new ConcurrentHashMap<>();
    private volatile boolean paused;
    private volatile KeyringConfirm confirm = KeyringConfirm.EVERY_TIME;

    private Keyring() {
    }

    public static Keyring get() {
        return INSTANCE;
    }

    public static boolean isAvailable() {
        return Aether.isConfigured();
    }

    public KeyringSnapshot snapshot(int account) {
        List<KeyringSnapshot.Account> others = new ArrayList<>();
        // Accounts that a passcode hides must not show up on the page of another one
        for (int other : AccountSwitcher.visibleAccounts()) {
            if (other != account) {
                others.add(describe(other));
            }
        }
        return new KeyringSnapshot(describe(account), others, paused, confirm,
                KeyringProtection.NONE, KeyringWarning.NONE, 0);
    }

    /** Newest first. */
    public List<KeyringEntry> history() {
        return new ArrayList<>();
    }

    public void setMode(long userId, KeyringMode mode) {
        modes.put(userId, mode);
        changed();
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
        changed();
    }

    public void setConfirm(KeyringConfirm confirm) {
        this.confirm = confirm;
        changed();
    }

    public void clearHistory() {
        changed();
    }

    private KeyringSnapshot.Account describe(int account) {
        long userId = UserConfig.getInstance(account).getClientUserId();
        return new KeyringSnapshot.Account(account, userId, false, modes.getOrDefault(userId, KeyringMode.ASK), 0, 0);
    }

    private static void changed() {
        AndroidUtilities.runOnUIThread(() -> NotificationCenter.getGlobalInstance()
                .postNotificationName(NotificationCenter.keyringDidChange));
    }
}
