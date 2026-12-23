package app.exteraless.badges;

import android.content.Context;
import android.content.SharedPreferences;

import com.exteragram.messenger.api.dto.BadgeDTO;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.util.Collections;

import app.exteraless.orbit.Orbit;
import app.exteraless.orbit.OrbitConnections;
import app.exteraless.orbit.OrbitLookup;

/**
 * The badge of an account connected to Orbit, as its owner sees it on the Orbit page.
 *
 * Kept apart from {@link ExtraBadgesController}: the owner sees the badge even when badges
 * of other people are hidden, and also while Orbit is out of reach.
 */
public final class OwnBadge {

    private static final String PREFS_NAME = "mauve_own_badge";
    private static final String KEY_EMOJI = "emoji_";
    private static final String KEY_TEXT = "text_";

    private OwnBadge() {
    }

    public static boolean isAvailable() {
        return ExtraBadgesController.areBadgesOn();
    }

    /** Null when the account has no badge as far as this device knows. */
    public static BadgeDTO lastKnown(long userId) {
        long emojiId = prefs().getLong(KEY_EMOJI + userId, 0);
        return emojiId != 0 ? new BadgeDTO(emojiId, prefs().getString(KEY_TEXT + userId, "")) : null;
    }

    /** Asks Orbit in the background and tells the screens when the answer is a new one. */
    public static void refresh(long userId) {
        if (!OrbitConnections.get().isConnected(userId) || !isAvailable()) {
            return;
        }
        Orbit.execute(() -> {
            try {
                JsonObject users = OrbitLookup.load(Collections.singletonList(userId));
                // A failed request says nothing about the badge
                if (users != null) {
                    JsonElement user = users.get(String.valueOf(userId));
                    long emojiId = user instanceof JsonObject ? OrbitLookup.badgeEmojiId((JsonObject) user) : 0;
                    store(userId, emojiId != 0 ? new BadgeDTO(emojiId, OrbitLookup.badgeDescription((JsonObject) user)) : null);
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
        });
    }

    private static synchronized void store(long userId, BadgeDTO badge) {
        // The account may have been disconnected while the answer was on its way
        if (!OrbitConnections.get().isConnected(userId)) {
            return;
        }
        BadgeDTO known = lastKnown(userId);
        if (badge == null) {
            forget(userId);
        } else if (!badge.equals(known)) {
            prefs().edit().putLong(KEY_EMOJI + userId, badge.getDocumentId()).putString(KEY_TEXT + userId, badge.getText()).apply();
        } else {
            return;
        }
        if (badge != null || known != null) {
            Orbit.notifyStateChanged();
        }
    }

    /** Call when the account isn't connected anymore. */
    public static synchronized void forget(long userId) {
        prefs().edit().remove(KEY_EMOJI + userId).remove(KEY_TEXT + userId).apply();
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
