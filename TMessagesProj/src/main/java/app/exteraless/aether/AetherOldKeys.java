package app.exteraless.aether;

import android.content.SharedPreferences;

import java.security.PrivateKey;
import java.util.Map;

/**
 * Keys that this phone gave up and the server may still accept. Each one is kept until the server
 * answers its revocation, and only for that.
 */
final class AetherOldKeys {

    /** Followed by the handle of the key; the value is its device ID. */
    private static final String KEY_OLD = "old_";

    private final SharedPreferences preferences;
    private final AetherAccounts accounts;
    private final AetherKeys keys;
    private final AetherApi api;

    AetherOldKeys(SharedPreferences preferences, AetherAccounts accounts, AetherKeys keys, AetherApi api) {
        this.preferences = preferences;
        this.accounts = accounts;
        this.keys = keys;
        this.api = api;
    }

    /** Works at once and without a connection. */
    void disconnect(long userId) {
        synchronized (accounts) {
            setAside(userId);
            accounts.onDisconnected(userId);
        }
    }

    String setAside(long userId) {
        return setAside(userId, accounts.deviceId(userId));
    }

    /**
     * Takes the key of an account to revoke it later. The account has to forget it right after.
     *
     * @param deviceId whose key it is: the account may have a new one by now
     * @return the handle of the key, null when there is nothing to revoke
     */
    String setAside(long userId, String deviceId) {
        synchronized (accounts) {
            if (deviceId == null || !deviceId.equals(accounts.deviceId(userId)) || !mayBeAccepted(userId)) {
                return null;
            }
            String handle = keys.setAside(userId);
            if (handle != null) {
                preferences.edit().putString(KEY_OLD + handle, deviceId).apply();
            }
            return handle;
        }
    }

    private boolean mayBeAccepted(long userId) {
        // An attempt that lost its connection may have worked out without this phone knowing
        return accounts.isActive(userId) || accounts.isConnecting(userId) || accounts.hasOpenAttempt(userId);
    }

    boolean isEmpty() {
        for (String key : preferences.getAll().keySet()) {
            if (key.startsWith(KEY_OLD)) {
                return false;
            }
        }
        return true;
    }

    /** Revokes what is left to revoke. Blocks. */
    synchronized void send() {
        for (Map.Entry<String, ?> entry : preferences.getAll().entrySet()) {
            if (entry.getKey().startsWith(KEY_OLD)) {
                String handle = entry.getKey().substring(KEY_OLD.length());
                AetherError.Kind error = revoke(handle, (String) entry.getValue());
                if (isAnswer(error)) {
                    forget(handle);
                } else if (error == AetherError.Kind.NETWORK) {
                    return;
                }
            }
        }
    }

    /** Asks once and forgets the key, whatever comes back. Blocks. */
    synchronized void sendOnce(String handle) {
        String deviceId = preferences.getString(KEY_OLD + handle, null);
        // Another pass may have sent it already
        if (deviceId != null) {
            revoke(handle, deviceId);
            forget(handle);
        }
    }

    /** Null on success. */
    private AetherError.Kind revoke(String handle, String deviceId) {
        PrivateKey key = keys.aside(handle);
        if (key == null) {
            return AetherError.Kind.KEY;
        }
        AetherApi.Result<Boolean> result = api.revoke(new AetherHttp.Signer(deviceId, key), deviceId);
        return result.isSuccessful() ? null : result.error.kind;
    }

    /** Whether asking again would change nothing. */
    private static boolean isAnswer(AetherError.Kind error) {
        return error == null || error == AetherError.Kind.UNKNOWN_DEVICE || error == AetherError.Kind.DEVICE_STATE
                || error == AetherError.Kind.BAD_REQUEST || error == AetherError.Kind.KEY;
    }

    private void forget(String handle) {
        keys.deleteAside(handle);
        preferences.edit().remove(KEY_OLD + handle).apply();
    }
}
