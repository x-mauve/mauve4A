package app.exteraless.orbit;

import android.content.SharedPreferences;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import okhttp3.Request;

/**
 * Requests on behalf of an account. Nothing is sent and nobody logs in while the
 * account isn't connected.
 *
 * Has no Android calls besides the preferences, so tests can run it. Everything
 * but {@link #forget} and {@link #expiresAt} blocks.
 */
final class OrbitSession {

    static final String ERROR_LOGIN = "login_failed";
    static final String ERROR_NOT_CONNECTED = "not_connected";

    private static final String KEY_TOKEN = "token_";
    private static final String KEY_EXPIRES = "expires_";
    private static final long RENEW_BEFORE = TimeUnit.DAYS.toMillis(7);

    static final class Token {
        final String value;
        final long expiresAt;

        Token(String value, long expiresAt) {
            this.value = value;
            this.expiresAt = expiresAt;
        }
    }

    /** Gets a new token, handing the old one over for revocation. Null when it failed. */
    interface Login {
        Token login(String oldToken);
    }

    private final OrbitHttp http;
    private final SharedPreferences tokens;
    private final OrbitConnections connections;
    private final LongSupplier clock;

    // Held during a login, so an account never logs in twice at once
    private final Map<Long, Object> loginLocks = new ConcurrentHashMap<>();
    // Accounts whose fresh token was refused; no more requests for them until a person asks
    private final Set<Long> refused = ConcurrentHashMap.newKeySet();
    // How many times an account was forgotten. Guarded by itself, never held during a request
    private final Map<Long, Integer> forgotten = new ConcurrentHashMap<>();

    OrbitSession(OrbitHttp http, SharedPreferences tokens, OrbitConnections connections, LongSupplier clock) {
        this.http = http;
        this.tokens = tokens;
        this.connections = connections;
        this.clock = clock;
    }

    /** Sends a request with the account's token, renewing it when needed. */
    OrbitHttp.Response send(long userId, Request.Builder request, OrbitHttp.Retry retry, Login login) {
        if (!connections.isConnected(userId)) {
            return OrbitHttp.Response.failure(ERROR_NOT_CONNECTED);
        }
        if (refused.contains(userId)) {
            return OrbitHttp.Response.failure(ERROR_LOGIN);
        }
        String token = token(userId, null, login);
        if (token == null) {
            return noToken(userId);
        }
        OrbitHttp.Response response = http.send(authorize(request, token), retry);
        if (!response.is(401)) {
            return response;
        }
        token = token(userId, token, login);
        if (token == null) {
            OrbitHttp.Response failure = noToken(userId);
            if (ERROR_LOGIN.equals(failure.code)) {
                refused.add(userId);
            }
            return failure;
        }
        response = http.send(authorize(request, token), retry);
        if (response.is(401)) {
            refused.add(userId);
        }
        return response;
    }

    private OrbitHttp.Response noToken(long userId) {
        return OrbitHttp.Response.failure(connections.isConnected(userId) ? ERROR_LOGIN : ERROR_NOT_CONNECTED);
    }

    /** Returns a token other than {@code rejected}, or null when there is none to use. */
    private String token(long userId, String rejected, Login login) {
        synchronized (loginLock(userId)) {
            // The account may have been disconnected while the request was on its way
            if (!connections.isConnected(userId)) {
                return null;
            }
            String token = storedToken(userId);
            long left = expiresAt(userId) - clock.getAsLong();
            boolean usable = token != null && !token.equals(rejected) && left > 0;
            if (usable && left > RENEW_BEFORE) {
                return token;
            }
            Token fresh = login(userId, token, false, login);
            if (fresh != null) {
                return fresh.value;
            }
            return usable && connections.isConnected(userId) ? token : null;
        }
    }

    /** Logs in even with a token at hand: that token may be the refused one. */
    boolean connect(long userId, Login login) {
        synchronized (loginLock(userId)) {
            return login(userId, storedToken(userId), true, login) != null;
        }
    }

    /** Lifts a refusal, because a person asked for something and not the app by itself. */
    void tryAgain(long userId) {
        refused.remove(userId);
    }

    /** Hides the mark and revokes the token. The account stays connected unless both worked. */
    boolean disconnect(long userId, Login login) {
        tryAgain(userId);
        OrbitHttp.Response hidden = send(userId, http.request("/v1/clients/me").delete(), OrbitHttp.Retry.NONE, login);
        if (!hidden.isSuccessful()) {
            return false;
        }
        synchronized (loginLock(userId)) {
            String token = storedToken(userId);
            if (token != null && !revoke(token, OrbitHttp.Retry.NONE)) {
                return false;
            }
            forget(userId);
            return true;
        }
    }

    /** Drops the token, the refusal and the connection. Safe on the UI thread. */
    void forget(long userId) {
        synchronized (forgotten) {
            forgotten.merge(userId, 1, Integer::sum);
            connections.setConnected(userId, false);
            tokens.edit().remove(KEY_TOKEN + userId).remove(KEY_EXPIRES + userId).apply();
            refused.remove(userId);
        }
    }

    /** When the stored token expires, 0 for none. */
    long expiresAt(long userId) {
        return tokens.getLong(KEY_EXPIRES + userId, 0);
    }

    /** The last token, or null. It may have expired or been refused. */
    String storedToken(long userId) {
        return tokens.getString(KEY_TOKEN + userId, null);
    }

    /** Whether the token no longer works. */
    boolean revoke(String token, OrbitHttp.Retry retry) {
        OrbitHttp.Response response = http.send(authorize(http.request("/v1/auth/session").delete(), token), retry);
        return response.isSuccessful() || response.is(401);
    }

    private Token login(long userId, String oldToken, boolean connect, Login login) {
        int before = timesForgotten(userId);
        Token fresh = login.login(oldToken);
        if (fresh == null) {
            return null;
        }
        synchronized (forgotten) {
            if (timesForgotten(userId) == before) {
                tokens.edit().putString(KEY_TOKEN + userId, fresh.value).putLong(KEY_EXPIRES + userId, fresh.expiresAt).apply();
                if (connect) {
                    refused.remove(userId);
                    connections.setConnected(userId, true);
                }
                return fresh;
            }
        }
        // The account logged out meanwhile, nobody would revoke this token later
        revoke(fresh.value, OrbitHttp.Retry.BACKGROUND);
        return null;
    }

    private int timesForgotten(long userId) {
        Integer times = forgotten.get(userId);
        return times != null ? times : 0;
    }

    private Object loginLock(long userId) {
        return loginLocks.computeIfAbsent(userId, id -> new Object());
    }

    private static Request authorize(Request.Builder request, String token) {
        return request.header("Authorization", "Bearer " + token).build();
    }
}
