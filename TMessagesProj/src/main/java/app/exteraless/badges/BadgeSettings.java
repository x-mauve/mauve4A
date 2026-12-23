package app.exteraless.badges;

import android.content.SharedPreferences;

/** Marks and badges of other people used to share one switch, and this splits it without surprising anybody. */
public final class BadgeSettings {

    private static final String KEY_BADGES = "OEShowExtraBadges";
    private static final String KEY_MARKS = "OEShowOthersMarks";

    private BadgeSettings() {
    }

    /** Whoever turned the old switch off hid the marks too. Also runs after an older backup is restored. */
    public static void migrate(SharedPreferences preferences) {
        if (!preferences.contains(KEY_MARKS) && !preferences.getBoolean(KEY_BADGES, true)) {
            preferences.edit().putBoolean(KEY_MARKS, false).apply();
        }
    }

    /** Stores the choice about marks, or hiding only the badges would look like the old switch on the next start. */
    static void onChanged(SharedPreferences preferences) {
        if (!preferences.contains(KEY_MARKS)) {
            preferences.edit().putBoolean(KEY_MARKS, true).apply();
        }
    }
}
