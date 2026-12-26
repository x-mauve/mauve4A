package app.exteraless.aether;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildConfig;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;

/** Entry point to Aether Native, the server that archives the deleted messages of an account. */
public final class Aether {

    private static final String PREFS_NAME = "mauve_aether_accounts";
    private static final String OVERVIEW_PREFS_NAME = "mauve_aether_overview";
    private static final String REVOCATIONS_PREFS_NAME = "mauve_aether_revocations";
    private static final int MAX_THREADS = 3;

    private static final Object lock = new Object();
    private static AetherKeys keys;
    private static boolean configRead;
    private static AetherConfig config;
    private static AetherApi api;
    private static AetherOverviewStore overviews;
    private static AetherRevocations revocations;
    private static ThreadPoolExecutor executor;
    private static ThreadPoolExecutor backgroundExecutor;

    private Aether() {
    }

    /** Builds without an address, a bot or a server key have no Aether at all. */
    public static boolean isConfigured() {
        return config() != null;
    }

    /** Null when not configured. */
    static AetherConfig config() {
        synchronized (lock) {
            if (!configRead) {
                config = AetherConfig.parse(BuildConfig.AETHER_NATIVE_URL, BuildConfig.AETHER_BOT,
                        BuildConfig.AETHER_NATIVE_SERVER_KEYS);
                configRead = true;
            }
            return config;
        }
    }

    /** Null when not configured. One for the whole app, because it remembers the clock's correction. */
    static AetherApi api() {
        synchronized (lock) {
            if (api == null && config() != null) {
                OkHttpClient client = new OkHttpClient.Builder()
                        .connectTimeout(10, TimeUnit.SECONDS)
                        .readTimeout(20, TimeUnit.SECONDS)
                        .writeTimeout(20, TimeUnit.SECONDS)
                        .callTimeout(30, TimeUnit.SECONDS)
                        .build();
                String userAgent = "Mauve/" + BuildConfig.MAUVE_VERSION_STRING
                        + " (" + BuildConfig.VERSION_CODE + "; Android " + Build.VERSION.SDK_INT + ")";
                api = new AetherApi(new AetherHttp(config, userAgent, client, () -> System.currentTimeMillis() / 1000));
            }
            return api;
        }
    }

    static AetherKeys keys() {
        synchronized (lock) {
            if (keys == null) {
                keys = new AetherKeyStore(preferences());
            }
            return keys;
        }
    }

    static AetherOverviewStore overviews() {
        synchronized (lock) {
            if (overviews == null) {
                // Kept out of the settings backup like the accounts
                overviews = new AetherOverviewStore(ApplicationLoader.applicationContext.getSharedPreferences(
                        OVERVIEW_PREFS_NAME, Context.MODE_PRIVATE), System::currentTimeMillis);
            }
            return overviews;
        }
    }

    static AetherRevocations revocations() {
        synchronized (lock) {
            if (revocations == null) {
                revocations = new AetherRevocations(ApplicationLoader.applicationContext.getSharedPreferences(
                        REVOCATIONS_PREFS_NAME, Context.MODE_PRIVATE));
            }
            return revocations;
        }
    }

    /** Everything about the accounts. Kept out of the settings backup: it is of no use on another phone. */
    static SharedPreferences preferences() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** Runs blocking Aether work. */
    static void execute(Runnable task) {
        synchronized (lock) {
            if (executor == null) {
                executor = createExecutor(MAX_THREADS, "aether");
            }
            executor.execute(task);
        }
    }

    /** The same for work that nobody waits for, one task at a time. */
    static void executeInBackground(Runnable task) {
        synchronized (lock) {
            if (backgroundExecutor == null) {
                backgroundExecutor = createExecutor(1, "aether-sync");
            }
            backgroundExecutor.execute(task);
        }
    }

    private static ThreadPoolExecutor createExecutor(int threads, String name) {
        ThreadPoolExecutor executor = new ThreadPoolExecutor(threads, threads, 30, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(), runnable -> new Thread(runnable, name));
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

}
