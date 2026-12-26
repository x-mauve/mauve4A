package app.exteraless.aether;

import android.content.SharedPreferences;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;

import java.security.PrivateKey;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * The state of every Telegram account of this phone in Aether, and the only place that changes it.
 *
 * What the server said is stored. Connecting and how it failed live in memory, so after a restart
 * the account is back to what it was before. Any thread.
 */
public final class AetherAccounts {

    private static final String KEY_STATE = "state_";
    private static final String KEY_LINK = "link_";
    private static final String KEY_DEVICE = "device_";
    /** The version of mauve that the server refused. */
    private static final String KEY_OUTDATED = "outdated_";

    /** States are stored under the server's names. */
    private static final String REVOKED = "revoked";

    /** How long a key may fail before it counts as broken, milliseconds. */
    private static final long MAX_DOUBT = 60_000;

    private static AetherAccounts instance;

    private static final class Attempt {
        final AetherState state;
        final AetherFailure failure;

        Attempt(AetherState state, AetherFailure failure) {
            this.state = state;
            this.failure = failure;
        }
    }

    private final SharedPreferences preferences;
    private final AetherKeys keys;
    private final Runnable onChange;
    private final int appVersion;
    private final LongSupplier clock;

    private final Map<Long, Attempt> attempts = new HashMap<>();
    // Android Keystore is slow, and the screens ask for the state often
    private final Map<Long, PrivateKey> loadedKeys = new HashMap<>();
    /** Since when requests of an account can't be signed, or their signatures are refused. */
    private final Map<Long, Long> doubted = new HashMap<>();

    AetherAccounts(SharedPreferences preferences, AetherKeys keys, Runnable onChange) {
        this(preferences, keys, onChange, BuildConfig.VERSION_CODE, () -> System.nanoTime() / 1_000_000);
    }

    /** @param clock milliseconds, never goes back */
    AetherAccounts(SharedPreferences preferences, AetherKeys keys, Runnable onChange, int appVersion, LongSupplier clock) {
        this.preferences = preferences;
        this.keys = keys;
        this.onChange = onChange;
        this.appVersion = appVersion;
        this.clock = clock;
    }

    public static synchronized AetherAccounts get() {
        if (instance == null) {
            instance = new AetherAccounts(Aether.preferences(), Aether.keys(), () -> AndroidUtilities.runOnUIThread(() ->
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.aetherStateDidChange)));
        }
        return instance;
    }

    public synchronized AetherState state(long userId) {
        Attempt attempt = attempts.get(userId);
        if (attempt != null) {
            return attempt.state;
        }
        return preferences.getInt(KEY_OUTDATED + userId, 0) == appVersion ? AetherState.UPDATE_NEEDED : settledState(userId);
    }

    /** Why the state is {@link AetherState#FAILED}, null when it isn't or nobody knows anymore. */
    public synchronized AetherFailure failure(long userId) {
        Attempt attempt = attempts.get(userId);
        return attempt != null ? attempt.failure : null;
    }

    boolean isActive(long userId) {
        return state(userId) == AetherState.CONNECTED;
    }

    boolean isConnecting(long userId) {
        return state(userId) == AetherState.CONNECTING;
    }

    /** Null without a key. */
    synchronized String deviceId(long userId) {
        return preferences.getString(KEY_DEVICE + userId, null);
    }

    /** Null without a key. */
    synchronized AetherHttp.Signer signer(long userId) {
        String deviceId = deviceId(userId);
        PrivateKey key = deviceId != null ? key(userId) : null;
        return key != null ? new AetherHttp.Signer(deviceId, key) : null;
    }

    /** Where the button of the state leads, null for nowhere. Comes from the server: see {@link AetherLinks}. */
    synchronized String link(long userId) {
        return attempts.containsKey(userId) ? null : preferences.getString(KEY_LINK + userId, null);
    }

    /** Whether Aether knows this phone, even if it doesn't serve it right now. */
    synchronized boolean isBound(long userId) {
        return isBound(settledState(userId));
    }

    /** Whether the server refuses a phone that it knows, for a reason that may pass any moment. */
    synchronized boolean isShutOut(long userId) {
        AetherState state = state(userId);
        return state == AetherState.NO_CONNECTION || state == AetherState.BLOCKED;
    }

    /** Whether the app was closed while it connected, and nobody knows how that ended. */
    synchronized boolean hasOpenAttempt(long userId) {
        // Not the settled state: Keystore may be busy right after a start, and the connection is good all the same
        return !attempts.containsKey(userId) && deviceId(userId) != null && !hasKey(storedState(userId));
    }

    /** Whether the server may accept the key of this phone, and takes its revocation then. */
    synchronized boolean canBeRevoked(long userId) {
        AetherState state = storedState(userId);
        // A device that isn't settled may have been connected without this phone knowing
        return deviceId(userId) != null && (state == AetherState.CONNECTED || !hasKey(state));
    }

    /** Takes the old key away, so the attempt can make a new one. */
    synchronized void onStarted(long userId) {
        change(userId, () -> {
            // Without its key an old connection is gone, and a new key must not bring it back
            AetherState before = settledState(userId);
            dropKey(userId);
            SharedPreferences.Editor editor = preferences.edit().remove(KEY_OUTDATED + userId);
            if (before == AetherState.REVOKED) {
                editor.putString(KEY_STATE + userId, REVOKED);
            } else if (before != AetherState.NO_ACCOUNT) {
                editor.remove(KEY_STATE + userId);
            }
            editor.apply();
            attempts.put(userId, new Attempt(AetherState.CONNECTING, null));
        });
    }

    synchronized void onRegistered(long userId, String deviceId) {
        if (isConnecting(userId)) {
            preferences.edit().putString(KEY_DEVICE + userId, deviceId).apply();
        }
    }

    /** The server's word about this phone. */
    synchronized void onSelf(long userId, AetherApi.Self self) {
        // It may be late and about a key that isn't used anymore
        if (self.deviceId.equals(deviceId(userId))) {
            doubted.remove(userId);
            settle(userId, self.state, self.link);
        }
    }

    /** @param failure null when the person has the bot blocked */
    synchronized void onFailed(long userId, AetherFailure failure) {
        // The account may have logged out meanwhile
        if (!isConnecting(userId)) {
            return;
        }
        change(userId, () -> {
            dropKey(userId);
            attempts.put(userId, new Attempt(failure != null ? AetherState.FAILED : AetherState.BOT_BLOCKED, failure));
        });
    }

    /** The server didn't say that the attempt before the restart had worked. */
    synchronized void dropOpenAttempt(long userId, String deviceId) {
        if (hasOpenAttempt(userId) && deviceId.equals(deviceId(userId))) {
            dropKey(userId);
        }
    }

    /**
     * Call after every request of an account.
     *
     * @param deviceId whose key signed the request, null while registering
     * @param error    null when the request worked
     */
    synchronized void report(long userId, String deviceId, AetherError error) {
        if (!Objects.equals(deviceId, deviceId(userId))) {
            // Late, the account has another key by now or none
            return;
        }
        if (error == null) {
            doubted.remove(userId);
            return;
        }
        if (error.kind == AetherError.Kind.UPDATE_REQUIRED) {
            change(userId, () -> {
                if (attempts.remove(userId) != null) {
                    dropKey(userId);
                }
                preferences.edit().putInt(KEY_OUTDATED + userId, appVersion).apply();
            });
            return;
        }
        if (!hasKey(settledState(userId))) {
            return;
        }
        switch (error.kind) {
            case DEVICE_STATE:
                settle(userId, error.state, error.link);
                break;
            case BAD_SIGNATURE:
            case KEY:
                // It may be a clock that is being corrected, or Keystore that is busy. Several requests may
                // leave at once, so their number says nothing
                Long since = doubted.putIfAbsent(userId, clock.getAsLong());
                if (since != null && clock.getAsLong() - since >= MAX_DOUBT) {
                    loseAccess(userId);
                }
                break;
            case UNKNOWN_DEVICE:
                loseAccess(userId);
                break;
        }
    }

    /** The key goes, what was received stays. */
    void onDisconnected(long userId) {
        forget(userId);
    }

    /** Call before the account is cleared. */
    public void onLogout(int account) {
        long userId = UserConfig.getInstance(account).getClientUserId();
        if (userId != 0) {
            AetherConnector.onLogout(userId);
            forget(userId);
            AetherChats.onLogout(userId);
            Aether.overviews().forget(userId);
            AetherSessions.onLogout(userId);
        }
    }

    synchronized void forget(long userId) {
        change(userId, () -> {
            dropKey(userId);
            attempts.remove(userId);
            preferences.edit().remove(KEY_STATE + userId).remove(KEY_LINK + userId).remove(KEY_OUTDATED + userId).apply();
        });
    }

    private void loseAccess(long userId) {
        if (settledState(userId) == AetherState.DEVICE_LIMIT) {
            // It never had access: the server forgets a phone that waits at the limit
            forget(userId);
        } else {
            settle(userId, REVOKED, null);
        }
    }

    private void settle(long userId, String name, String link) {
        AetherState state = parse(name);
        if (state == null) {
            return;
        }
        change(userId, () -> {
            attempts.remove(userId);
            if (!hasKey(state)) {
                dropKey(userId);
            }
            preferences.edit().putString(KEY_STATE + userId, name).putString(KEY_LINK + userId, link)
                    .remove(KEY_OUTDATED + userId).apply();
        });
    }

    private void change(long userId, Runnable change) {
        AetherState oldState = state(userId);
        AetherFailure oldFailure = failure(userId);
        change.run();
        if (state(userId) != oldState || failure(userId) != oldFailure) {
            onChange.run();
        }
    }

    private AetherState settledState(long userId) {
        AetherState state = storedState(userId);
        if (hasKey(state) && key(userId) == null) {
            // Android restores the preferences on another phone, but never the key. Not stored: it may be there next time
            return isBound(state) ? AetherState.REVOKED : AetherState.NOT_CONNECTED;
        }
        return state;
    }

    /** What the server said last. */
    private AetherState storedState(long userId) {
        AetherState state = parse(preferences.getString(KEY_STATE + userId, null));
        return state != null ? state : AetherState.NOT_CONNECTED;
    }

    private static boolean isBound(AetherState state) {
        return state == AetherState.CONNECTED || state == AetherState.NO_CONNECTION || state == AetherState.BLOCKED;
    }

    private static boolean hasKey(AetherState state) {
        return isBound(state) || state == AetherState.DEVICE_LIMIT;
    }

    private PrivateKey key(long userId) {
        PrivateKey key = loadedKeys.get(userId);
        if (key == null) {
            key = keys.get(userId);
            if (key != null) {
                loadedKeys.put(userId, key);
            }
        }
        return key;
    }

    private void dropKey(long userId) {
        doubted.remove(userId);
        loadedKeys.remove(userId);
        keys.delete(userId);
        preferences.edit().remove(KEY_DEVICE + userId).apply();
    }

    /** Null for "pending" and for what a newer server may add. */
    private static AetherState parse(String name) {
        if (name == null) {
            return null;
        }
        switch (name) {
            case "active":
                return AetherState.CONNECTED;
            case "no_account":
                return AetherState.NO_ACCOUNT;
            case "no_connection":
                return AetherState.NO_CONNECTION;
            case "blocked":
                return AetherState.BLOCKED;
            case "device_limit":
                return AetherState.DEVICE_LIMIT;
            case REVOKED:
                return AetherState.REVOKED;
            default:
                return null;
        }
    }
}
