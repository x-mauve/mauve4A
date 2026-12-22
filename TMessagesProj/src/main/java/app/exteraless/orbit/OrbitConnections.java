package app.exteraless.orbit;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;

/**
 * Which Telegram accounts their owners connected to Orbit.
 *
 * Kept apart from the tokens: a token expires and renews by itself, a connection
 * ends only when its owner says so, deletes the data or logs out of Telegram.
 */
public final class OrbitConnections {

    private static final String PREFS_NAME = "mauve_orbit_connections";
    private static final String KEY_CONNECTED = "connected_";

    private static volatile OrbitConnections instance;

    private final SharedPreferences prefs;

    OrbitConnections(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    public static OrbitConnections get() {
        OrbitConnections current = instance;
        if (current == null) {
            synchronized (OrbitConnections.class) {
                current = instance;
                if (current == null) {
                    instance = current = new OrbitConnections(
                            ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE));
                }
            }
        }
        return current;
    }

    public boolean isConnected(long userId) {
        return userId != 0 && prefs.getBoolean(KEY_CONNECTED + userId, false);
    }

    void setConnected(long userId, boolean connected) {
        if (connected && userId != 0) {
            prefs.edit().putBoolean(KEY_CONNECTED + userId, true).apply();
        } else {
            prefs.edit().remove(KEY_CONNECTED + userId).apply();
        }
    }
}
