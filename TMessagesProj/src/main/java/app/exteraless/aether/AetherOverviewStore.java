package app.exteraless.aether;

import android.content.SharedPreferences;

import com.google.gson.JsonParser;

import java.util.function.LongSupplier;

/** The last numbers of every account, so the page has something to show at once and without a connection. Any thread. */
final class AetherOverviewStore {

    /** How long nobody has to ask again, in milliseconds. */
    static final long FRESH = 60_000;

    private static final String KEY_OVERVIEW = "overview_";
    private static final String KEY_SAVED_AT = "saved_at_";

    private final SharedPreferences preferences;
    private final LongSupplier clockMillis;

    AetherOverviewStore(SharedPreferences preferences, LongSupplier clockMillis) {
        this.preferences = preferences;
        this.clockMillis = clockMillis;
    }

    /** Null when there was none. */
    AetherOverview last(long userId) {
        try {
            String copy = preferences.getString(KEY_OVERVIEW + userId, null);
            return copy != null ? AetherOverview.parse(JsonParser.parseString(copy).getAsJsonObject()) : null;
        } catch (RuntimeException e) {
            // Another version of the app may have saved something else. The next answer replaces it
            return null;
        }
    }

    boolean isStale(long userId) {
        if (last(userId) == null) {
            return true;
        }
        long age = clockMillis.getAsLong() - preferences.getLong(KEY_SAVED_AT + userId, 0);
        // The person may have set the clock back
        return age < 0 || age >= FRESH;
    }

    void save(long userId, AetherOverview overview) {
        preferences.edit().putString(KEY_OVERVIEW + userId, overview.json.toString())
                .putLong(KEY_SAVED_AT + userId, clockMillis.getAsLong()).apply();
    }

    /** Something may have changed the numbers. The old ones stay until new ones come. */
    void expire(long userId) {
        preferences.edit().remove(KEY_SAVED_AT + userId).apply();
    }

    void forget(long userId) {
        preferences.edit().remove(KEY_OVERVIEW + userId).remove(KEY_SAVED_AT + userId).apply();
    }
}
