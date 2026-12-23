package app.exteraless.orbit;

import android.os.Build;
import android.provider.Settings;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.util.Locale;

/** The name a backup carries, so its owner can tell their devices apart. */
public final class OrbitDevice {

    private OrbitDevice() {
    }

    public static String name() {
        String given = null;
        try {
            given = Settings.Global.getString(ApplicationLoader.applicationContext.getContentResolver(), Settings.Global.DEVICE_NAME);
        } catch (Exception e) {
            FileLog.e(e);
        }
        return pick(given, Build.MANUFACTURER, Build.MODEL);
    }

    /** @param given the name from the system settings, null when the system has none */
    static String pick(String given, String manufacturer, String model) {
        if (given != null && !given.trim().isEmpty()) {
            return given.trim();
        }
        // Some brands report a bare code as the model
        boolean branded = manufacturer == null || manufacturer.isEmpty()
                || model.toLowerCase(Locale.ROOT).startsWith(manufacturer.toLowerCase(Locale.ROOT));
        return branded ? model : manufacturer + " " + model;
    }
}
