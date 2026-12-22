package app.exteraless.orbit;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.TextUtils;

import com.google.gson.JsonObject;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import okhttp3.Request;

/**
 * Orbit tokens of the logged-in Telegram accounts, one per account.
 *
 * Ownership of an account is proven with Mini App init data: Telegram signs it
 * with the token of the Orbit bot, so the server can trust the user id inside.
 * The Mini App itself is never opened, only its URL is requested.
 */
public final class OrbitAccounts {

    private static final String PREFS_NAME = "mauve_orbit_tokens";
    private static final String KEY_TOKEN = "token_";
    private static final String KEY_EXPIRES = "expires_";
    private static final long RENEW_BEFORE = TimeUnit.DAYS.toMillis(7);
    private static final long INIT_DATA_TIMEOUT_SECONDS = 30;

    static final String ERROR_LOGIN = "login_failed";
    static final String ERROR_UNSUPPORTED = "unsupported_version";

    private static final Object[] locks = new Object[UserConfig.MAX_ACCOUNT_COUNT];
    // Accounts whose fresh token was refused; no more requests for them until the next app start
    private static final Set<Long> refused = ConcurrentHashMap.newKeySet();

    static {
        for (int i = 0; i < locks.length; i++) {
            locks[i] = new Object();
        }
    }

    private OrbitAccounts() {
    }

    /** Sends a request on behalf of an account, logging in first when needed. Blocks. */
    static OrbitHttp.Response send(int account, long userId, Request.Builder request, OrbitHttp.Retry retry) {
        if (!Orbit.isConfigured() || Orbit.isBelowMinimumVersion()) {
            return OrbitHttp.Response.failure(ERROR_UNSUPPORTED);
        }
        if (refused.contains(userId)) {
            return OrbitHttp.Response.failure(ERROR_LOGIN);
        }
        String token = token(account, userId, null);
        if (token == null) {
            return OrbitHttp.Response.failure(ERROR_LOGIN);
        }
        OrbitHttp.Response response = Orbit.http().send(authorize(request, token), retry);
        if (!response.is(401)) {
            return response;
        }
        token = token(account, userId, token);
        if (token == null) {
            refused.add(userId);
            return OrbitHttp.Response.failure(ERROR_LOGIN);
        }
        response = Orbit.http().send(authorize(request, token), retry);
        if (response.is(401)) {
            refused.add(userId);
        }
        return response;
    }

    private static Request authorize(Request.Builder request, String token) {
        return request.header("Authorization", "Bearer " + token).build();
    }

    /** Returns a token other than {@code rejected}, or null when the login failed. */
    private static String token(int account, long userId, String rejected) {
        synchronized (locks[account]) {
            String token = prefs().getString(KEY_TOKEN + userId, null);
            long left = prefs().getLong(KEY_EXPIRES + userId, 0) - System.currentTimeMillis();
            boolean usable = token != null && !token.equals(rejected) && left > 0;
            if (usable && left > RENEW_BEFORE) {
                return token;
            }
            String fresh = login(account, userId, token);
            return fresh != null ? fresh : usable ? token : null;
        }
    }

    private static String login(int account, long userId, String oldToken) {
        String initData = requestInitData(account, userId);
        if (initData == null) {
            return null;
        }
        JsonObject body = new JsonObject();
        body.addProperty("init_data", initData);
        Request.Builder request = Orbit.http().request("/v1/auth/login").post(OrbitHttp.body(body));
        if (oldToken != null) {
            // Lets the server revoke the token being replaced
            request.header("Authorization", "Bearer " + oldToken);
        }
        OrbitHttp.Response response = Orbit.http().send(request.build(), OrbitHttp.Retry.NONE);
        if (!response.isSuccessful() || response.body == null) {
            FileLog.e("orbit: login failed: " + response);
            return null;
        }
        String token = OrbitConfig.string(response.body, "token");
        String expires = OrbitConfig.string(response.body, "expires_at");
        if (TextUtils.isEmpty(token) || expires == null || OrbitConfig.number(response.body, "user_id", 0) != userId) {
            FileLog.e("orbit: unexpected login answer: " + response);
            return null;
        }
        long expiresAt;
        try {
            expiresAt = Instant.parse(expires).toEpochMilli();
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
        if (UserConfig.getInstance(account).getClientUserId() != userId) {
            // The account logged out meanwhile, nobody would revoke this token later
            revoke(token);
            return null;
        }
        prefs().edit().putString(KEY_TOKEN + userId, token).putLong(KEY_EXPIRES + userId, expiresAt).apply();
        return token;
    }

    /** Forgets the account's token and revokes it on the server. Call before the account is cleared. */
    public static void onLogout(int account) {
        long userId = UserConfig.getInstance(account).getClientUserId();
        if (!Orbit.isConfigured() || userId == 0) {
            return;
        }
        String token = prefs().getString(KEY_TOKEN + userId, null);
        forget(userId);
        if (token != null) {
            Orbit.execute(() -> revoke(token));
        }
    }

    /** Deletes everything Orbit holds about the account: its badge, client mark, backup and tokens. Blocks. */
    public static boolean eraseData(int account, long userId) {
        OrbitHttp.Response response = send(account, userId, Orbit.http().request("/v1/me").delete(), OrbitHttp.Retry.NONE);
        if (!response.isSuccessful()) {
            FileLog.e("orbit: erasing data failed: " + response);
            return false;
        }
        forget(userId);
        return true;
    }

    static void forget(long userId) {
        prefs().edit().remove(KEY_TOKEN + userId).remove(KEY_EXPIRES + userId).apply();
        refused.remove(userId);
    }

    private static void revoke(String token) {
        Request.Builder request = Orbit.http().request("/v1/auth/session").delete();
        OrbitHttp.Response response = Orbit.http().send(authorize(request, token), OrbitHttp.Retry.BACKGROUND);
        if (!response.isSuccessful() && !response.is(401)) {
            FileLog.e("orbit: logout failed: " + response);
        }
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static String requestInitData(int account, long userId) {
        String[] result = new String[1];
        CountDownLatch latch = new CountDownLatch(1);
        AndroidUtilities.runOnUIThread(() -> {
            if (UserConfig.getInstance(account).getClientUserId() != userId) {
                latch.countDown();
                return;
            }
            requestInitData(account, initData -> {
                result[0] = initData;
                latch.countDown();
            });
        });
        try {
            if (!latch.await(INIT_DATA_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                FileLog.e("orbit: init data request timed out");
                return null;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
        return result[0];
    }

    private static void requestInitData(int account, Utilities.Callback<String> callback) {
        MessagesController controller = MessagesController.getInstance(account);
        controller.getUserNameResolver().resolve(BuildConfig.MAUVE_ORBIT_BOT, peerId -> {
            TLRPC.InputUser bot = peerId != null && peerId > 0 ? controller.getInputUser(peerId) : null;
            if (bot == null || bot instanceof TLRPC.TL_inputUserEmpty) {
                FileLog.e("orbit: bot not found");
                callback.run(null);
                return;
            }
            // Only the bot's Main Mini App carries the signed user data
            TLRPC.TL_messages_requestMainWebView req = new TLRPC.TL_messages_requestMainWebView();
            req.peer = controller.getInputPeer(peerId);
            req.bot = bot;
            req.platform = "android";
            ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> {
                String initData = null;
                if (response instanceof TLRPC.TL_webViewResultUrl) {
                    initData = extractInitData(((TLRPC.TL_webViewResultUrl) response).url);
                    if (initData == null) {
                        FileLog.e("orbit: no init data in the Mini App URL");
                    }
                } else if (error != null) {
                    FileLog.e("orbit: init data request failed: " + error.text);
                }
                callback.run(initData);
            });
        });
    }

    // Telegram puts the signed data into the URL fragment as tgWebAppData
    private static String extractInitData(String url) {
        if (TextUtils.isEmpty(url)) {
            return null;
        }
        String fragment = Uri.parse(url).getEncodedFragment();
        if (TextUtils.isEmpty(fragment)) {
            return null;
        }
        for (String part : fragment.split("&")) {
            if (part.startsWith("tgWebAppData=")) {
                return Uri.decode(part.substring("tgWebAppData=".length()));
            }
        }
        return null;
    }
}
