package app.exteraless.aether;

import android.os.Build;
import android.provider.Settings;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.util.Locale;

/** What the bot and the other phones of the account call this one. */
final class AetherPhoneName {

    /** In code points, the most the server takes. */
    private static final int MAX_LENGTH = 64;

    private AetherPhoneName() {
    }

    static String get() {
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
        String name = clean(given);
        if (name.isEmpty()) {
            // Some brands report a bare code as the model
            boolean branded = manufacturer == null || manufacturer.isEmpty()
                    || model.toLowerCase(Locale.ROOT).startsWith(manufacturer.toLowerCase(Locale.ROOT));
            name = clean(branded ? model : manufacturer + " " + model);
        }
        return name.isEmpty() ? "Android" : name;
    }

    private static String clean(String name) {
        if (name == null) {
            return "";
        }
        StringBuilder result = new StringBuilder();
        name.trim().codePoints().filter(symbol -> !Character.isISOControl(symbol)).limit(MAX_LENGTH).forEach(result::appendCodePoint);
        return result.toString().trim();
    }
}
