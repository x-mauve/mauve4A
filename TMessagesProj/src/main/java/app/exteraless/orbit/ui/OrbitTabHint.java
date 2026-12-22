package app.exteraless.orbit.ui;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;

import app.exteraless.orbit.Orbit;

/** The "!" on the Orbit tab, there until the page is opened for the first time on this device. */
public final class OrbitTabHint {

    // Not in the Orbit preferences: those are cleared when the stored config is broken
    private static final String PREFS_NAME = "mauve_orbit_page";
    private static final String KEY_OPENED = "opened";

    private OrbitTabHint() {
    }

    public static boolean isNeeded() {
        return !prefs().getBoolean(KEY_OPENED, false);
    }

    public static void onOpened() {
        if (isNeeded()) {
            prefs().edit().putBoolean(KEY_OPENED, true).apply();
            Orbit.notifyStateChanged();
        }
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
