package app.exteraless.orbit;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.text.TextUtils;

import com.google.gson.JsonObject;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.Utilities;

import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import tw.nekomimi.nekogram.utils.GsonUtil;

/**
 * Entry point to Mauve Orbit, the backend of mauve's server-side features.
 *
 * Holds the public config and answers what is available right now. The last
 * config is kept on disk and used however old it is while Orbit is unreachable;
 * without one every client feature is on and every Orbit module is off.
 */
public final class Orbit {

    public static final String MODULE_BADGES = "badges";
    public static final String MODULE_CLIENTS = "clients";
    public static final String MODULE_BACKUP = "backup";

    private static final String PREFS_NAME = "mauve_orbit";
    private static final String KEY_CONFIG = "config";
    private static final String KEY_CONFIG_ETAG = "config_etag";
    private static final String KEY_CONFIG_TIME = "config_time";

    private static final Object lock = new Object();
    private static volatile boolean loaded;
    private static volatile OrbitConfig config;
    private static OrbitHttp http;
    private static ExecutorService executor;

    // UI thread only
    private static boolean refreshing;
    private static boolean refreshedSinceStart;
    private static final ArrayList<Utilities.Callback<Boolean>> refreshCallbacks = new ArrayList<>();
    private static final Runnable refreshRunnable = () -> {
        // In the background the next resume does it
        if (!ApplicationLoader.mainInterfacePaused) {
            refreshIfDue();
        }
    };

    private Orbit() {
    }

    /** Builds without a server address have no Orbit at all. */
    public static boolean isConfigured() {
        return !TextUtils.isEmpty(BuildConfig.MAUVE_ORBIT_URL) && !TextUtils.isEmpty(BuildConfig.MAUVE_ORBIT_BOT);
    }

    /** The last known config, or null when none was ever received. */
    public static OrbitConfig config() {
        if (loaded) {
            return config;
        }
        if (!isConfigured() || ApplicationLoader.applicationContext == null) {
            return null;
        }
        synchronized (lock) {
            if (!loaded) {
                String stored = prefs().getString(KEY_CONFIG, null);
                if (stored != null) {
                    try {
                        config = OrbitConfig.parse(GsonUtil.toJsonObject(stored), BuildConfig.VERSION_CODE);
                    } catch (Exception e) {
                        FileLog.e("orbit: stored config is broken", e);
                        prefs().edit().clear().apply();
                    }
                }
                loaded = true;
            }
        }
        return config;
    }

    public static boolean isBelowMinimumVersion() {
        OrbitConfig current = config();
        return current != null && current.minimum != null && BuildConfig.VERSION_CODE < current.minimum.code;
    }

    /** Whether the module may be used: it is on, and this version of mauve is still supported. */
    public static boolean hasModule(String id) {
        OrbitConfig current = config();
        return current != null && current.hasModule(id) && !isBelowMinimumVersion();
    }

    /** Limit for the size of a backup, 0 when unknown. */
    public static long maxBackupBytes() {
        OrbitConfig current = config();
        return current != null ? OrbitConfig.number(current.module(MODULE_BACKUP), "max_data_bytes", 0) : 0;
    }

    /** Call when the app comes to the foreground. */
    public static void onResume() {
        if (isConfigured()) {
            refreshIfDue();
        }
    }

    private static void refreshIfDue() {
        AndroidUtilities.cancelRunOnUIThread(refreshRunnable);
        if (refreshing) {
            return;
        }
        OrbitConfig current = config();
        long interval = TimeUnit.SECONDS.toMillis(current != null ? current.refreshIntervalSeconds : 3600);
        long left = prefs().getLong(KEY_CONFIG_TIME, 0) + interval - System.currentTimeMillis();
        if (current != null && refreshedSinceStart && left > 0 && left <= interval) {
            AndroidUtilities.runOnUIThread(refreshRunnable, left);
            return;
        }
        refresh(OrbitHttp.Retry.BACKGROUND);
    }

    /** Asks for the config right away. UI thread in and out; true when the server answered. */
    public static void refreshNow(Utilities.Callback<Boolean> callback) {
        if (!isConfigured()) {
            callback.run(false);
            return;
        }
        refreshCallbacks.add(callback);
        if (!refreshing) {
            AndroidUtilities.cancelRunOnUIThread(refreshRunnable);
            refresh(OrbitHttp.Retry.NONE);
        }
    }

    private static void refresh(OrbitHttp.Retry retry) {
        refreshing = true;
        execute(() -> {
            OrbitConfig fresh = null;
            boolean received = false;
            try {
                Request.Builder request = http().request("/v1/config");
                String etag = prefs().getString(KEY_CONFIG_ETAG, null);
                if (etag != null && config() != null) {
                    request.header("If-None-Match", etag);
                }
                OrbitHttp.Response response = http().send(request.build(), retry);
                if (response.isNotModified()) {
                    received = true;
                    prefs().edit().putLong(KEY_CONFIG_TIME, System.currentTimeMillis()).apply();
                } else if (response.isSuccessful() && response.body != null) {
                    received = true;
                    fresh = save(response.body, response.etag);
                } else {
                    FileLog.e("orbit: config failed: " + response);
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
            final OrbitConfig newConfig = fresh;
            final boolean success = received;
            AndroidUtilities.runOnUIThread(() -> {
                refreshing = false;
                if (newConfig != null) {
                    // Swapped on the UI thread, so no screen sees a feature go off halfway through its own work
                    synchronized (lock) {
                        config = newConfig;
                        loaded = true;
                    }
                }
                // After a failure the next resume tries again
                refreshedSinceStart |= success;
                if (success) {
                    refreshIfDue();
                }
                if (newConfig != null) {
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.orbitConfigDidLoad);
                }
                ArrayList<Utilities.Callback<Boolean>> callbacks = new ArrayList<>(refreshCallbacks);
                refreshCallbacks.clear();
                for (Utilities.Callback<Boolean> callback : callbacks) {
                    callback.run(success);
                }
            });
        });
    }

    private static OrbitConfig save(JsonObject json, String etag) {
        OrbitConfig parsed = OrbitConfig.parse(json, BuildConfig.VERSION_CODE);
        SharedPreferences.Editor editor = prefs().edit()
                .putString(KEY_CONFIG, json.toString())
                .putLong(KEY_CONFIG_TIME, System.currentTimeMillis());
        if (etag != null) {
            editor.putString(KEY_CONFIG_ETAG, etag);
        } else {
            editor.remove(KEY_CONFIG_ETAG);
        }
        editor.apply();
        return parsed;
    }

    /**
     * Tells the screens that a connection, the backup account, auto-save or the last save changed.
     * Any thread. Never posts right away, so a screen can't be asked to update while it reads the state.
     */
    public static void notifyStateChanged() {
        AndroidUtilities.runOnUIThread(() ->
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.orbitStateDidChange));
    }

    static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    static OrbitHttp http() {
        synchronized (lock) {
            if (http == null) {
                OkHttpClient client = new OkHttpClient.Builder()
                        .connectTimeout(10, TimeUnit.SECONDS)
                        .readTimeout(20, TimeUnit.SECONDS)
                        .writeTimeout(20, TimeUnit.SECONDS)
                        .callTimeout(60, TimeUnit.SECONDS)
                        .build();
                String userAgent = "Mauve/" + BuildConfig.MAUVE_VERSION_STRING
                        + " (" + BuildConfig.VERSION_CODE + "; Android " + Build.VERSION.SDK_INT + ")";
                http = new OrbitHttp(BuildConfig.MAUVE_ORBIT_URL, userAgent, client, Thread::sleep);
            }
            return http;
        }
    }

    /** Runs blocking Orbit work. Requests may sleep between retries, hence several threads. */
    public static void execute(Runnable task) {
        ExecutorService current;
        synchronized (lock) {
            if (executor == null) {
                ThreadPoolExecutor pool = new ThreadPoolExecutor(4, 4, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>(),
                        runnable -> new Thread(runnable, "orbit"));
                pool.allowCoreThreadTimeOut(true);
                executor = pool;
            }
            current = executor;
        }
        current.execute(task);
    }
}
