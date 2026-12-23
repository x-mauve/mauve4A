package app.exteraless.badges;

import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;

import androidx.core.content.ContextCompat;

import com.exteragram.messenger.api.dto.BadgeDTO;
import com.exteragram.messenger.api.model.ProfileStatus;
import com.exteragram.messenger.badges.BadgesController;
import com.exteragram.messenger.badges.source.BadgeInfo;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.AnimatedEmojiDrawable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import app.exteraless.OpenExteraConfig;
import app.exteraless.orbit.Orbit;
import app.exteraless.orbit.OrbitConfig;
import app.exteraless.orbit.OrbitFeatures;
import app.exteraless.orbit.OrbitLookup;

/**
 * Loads badges and client marks from Mauve Orbit.
 *
 * Views call {@link #request} while binding; ids are batched into a single
 * lookup and the result is announced with {@link NotificationCenter#extraBadgesDidLoad}.
 * Badges land in {@link BadgesController}'s source, so existing drawing code and
 * plugins see them without changes.
 */
public final class ExtraBadgesController {

    private static final long DISK_TTL = TimeUnit.DAYS.toMillis(7);
    private static final long BATCH_DELAY = 300;
    /** Every bind asks again, so don't hammer a server that is down. */
    private static final long FAILURE_PAUSE = TimeUnit.SECONDS.toMillis(30);

    private static final String USERS_PREFS_NAME = "exteraless_extrabadges_users";

    private static final class Entry {
        final long time;
        final boolean client;

        Entry(long time, boolean client) {
            this.time = time;
            this.client = client;
        }
    }

    private static final ConcurrentHashMap<Long, Entry> entries = new ConcurrentHashMap<>();
    private static final HashSet<Long> pending = new HashSet<>();
    private static final HashSet<Long> inFlight = new HashSet<>();
    private static boolean flushScheduled;
    private static volatile boolean diskLoaded;
    private static volatile long failedAt;
    // UI thread only: what the loaded entries were filtered by
    private static boolean observing;
    private static boolean badgesShown;
    private static boolean marksShown;

    private ExtraBadgesController() {
    }

    public static boolean isEnabled() {
        return showsBadges() || showsMarks();
    }

    private static boolean showsBadges() {
        return OpenExteraConfig.showExtraBadges.Bool() && areBadgesOn();
    }

    private static boolean showsMarks() {
        return OpenExteraConfig.showOthersMarks.Bool() && areMarksOn();
    }

    public static boolean isAvailable() {
        return areBadgesOn() || areMarksOn();
    }

    static boolean areBadgesOn() {
        return Orbit.hasModule(Orbit.MODULE_BADGES) && OrbitFeatures.isEnabled(OrbitFeatures.BADGES);
    }

    private static boolean areMarksOn() {
        return ClientMarkSync.isAvailable();
    }

    /** Loads cached lookups ahead of time and starts following the Orbit config. */
    public static void warmUp() {
        if (!observing) {
            observing = true;
            badgesShown = areBadgesOn();
            marksShown = areMarksOn();
            NotificationCenter.getGlobalInstance().addObserver((id, account, args) -> onConfigChanged(), NotificationCenter.orbitConfigDidLoad);
        }
        if (isEnabled()) {
            ensureDiskLoaded();
        }
    }

    private static void onConfigChanged() {
        boolean badges = areBadgesOn();
        boolean marks = areMarksOn();
        if (badges != badgesShown || marks != marksShown) {
            badgesShown = badges;
            marksShown = marks;
            clear();
        }
    }

    /** Queues a lookup for the user unless fresh data is already cached. */
    public static void request(long userId) {
        if (userId <= 0 || !isEnabled()) {
            return;
        }
        ensureDiskLoaded();
        Entry entry = entries.get(userId);
        if (entry != null && System.currentTimeMillis() - entry.time < lookupTtl()) {
            return;
        }
        if (Math.abs(System.currentTimeMillis() - failedAt) < FAILURE_PAUSE) {
            return;
        }
        synchronized (pending) {
            if (inFlight.contains(userId) || !pending.add(userId) || flushScheduled) {
                return;
            }
            flushScheduled = true;
        }
        AndroidUtilities.runOnUIThread(ExtraBadgesController::flush, BATCH_DELAY);
    }

    /** The one mauve icon to draw next to a name outside the profile. */
    public static final class NameBadge {
        /** Non-null for the unique badge; null when only the client mark applies. */
        public final BadgeDTO badge;
        public final boolean clientMark;

        private NameBadge(BadgeDTO badge, boolean clientMark) {
            this.badge = badge;
            this.clientMark = clientMark;
        }
    }

    /**
     * Returns the mauve icon to draw next to a name outside the profile, or null.
     * The unique badge wins over the client mark.
     */
    public static NameBadge getNameBadge(TLRPC.User user) {
        if (user == null || user.verified || user.scam || user.fake || UserObject.isUserSelf(user) || !isEnabled()) {
            return null;
        }
        request(user.id);
        BadgeDTO badge = showsBadges() ? BadgesController.INSTANCE.getApiBadgeSource().getBadge(user.id, true) : null;
        if (badge != null) {
            return new NameBadge(badge, false);
        }
        return isClient(user.id) ? new NameBadge(null, true) : null;
    }

    /** The local client mark, drawn where a cell shows a single name icon. */
    public static Drawable getClientMarkDrawable(int size) {
        Drawable seal = ContextCompat.getDrawable(ApplicationLoader.applicationContext, R.drawable.msg_exteraless_seal).mutate();
        return new AnimatedEmojiDrawable.WrapSizeDrawable(seal, size, size);
    }

    public static boolean isClient(long userId) {
        if (!showsMarks()) {
            return false;
        }
        ensureDiskLoaded();
        Entry entry = entries.get(userId);
        return entry != null && entry.client;
    }

    private static long lookupTtl() {
        OrbitConfig config = Orbit.config();
        // Nothing is looked up without a config
        return config != null ? TimeUnit.SECONDS.toMillis(config.lookupTtlSeconds) : Long.MAX_VALUE;
    }

    /** Call after a switch moved: what was loaded is filtered by the old choice. */
    public static void onSettingsChanged() {
        BadgeSettings.onChanged(OpenExteraConfig.getPreferences());
        // Turning something on must not wait for a pause after an old failure
        failedAt = 0;
        clear();
    }

    /** Forgets every loaded badge and mark. The views that hear of it ask again. */
    private static void clear() {
        ArrayList<Long> ids = new ArrayList<>(entries.keySet());
        entries.clear();
        BadgesController.INSTANCE.getApiBadgeSource().clear();
        usersPrefs().edit().clear().apply();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.extraBadgesDidLoad, ids);
    }

    /** Refetches the user, e.g. after the own mark was toggled; cached data stays visible meanwhile. */
    public static void invalidate(long userId) {
        Entry entry = entries.get(userId);
        if (entry != null) {
            entries.put(userId, new Entry(0, entry.client));
        }
        request(userId);
    }

    private static SharedPreferences usersPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(USERS_PREFS_NAME, 0);
    }

    // Stale entries are still shown until a lookup refreshes them; week-old ones are dropped
    private static void ensureDiskLoaded() {
        if (diskLoaded) {
            return;
        }
        synchronized (entries) {
            if (diskLoaded) {
                return;
            }
            long now = System.currentTimeMillis();
            SharedPreferences preferences = usersPrefs();
            SharedPreferences.Editor editor = null;
            for (java.util.Map.Entry<String, ?> stored : preferences.getAll().entrySet()) {
                try {
                    long id = Long.parseLong(stored.getKey());
                    JSONObject json = new JSONObject(String.valueOf(stored.getValue()));
                    long time = json.optLong("t");
                    if (now - time > DISK_TTL) {
                        throw new IllegalStateException("expired");
                    }
                    entries.putIfAbsent(id, new Entry(time, showsMarks() && json.optBoolean("c")));
                    long emojiId = json.optLong("e");
                    if (emojiId > 0 && showsBadges() && BadgesController.INSTANCE.getApiBadgeSource().getInfo(id) == null) {
                        BadgesController.INSTANCE.getApiBadgeSource().put(id, new BadgeInfo(new BadgeDTO(emojiId, json.optString("d", "")), ProfileStatus.DEFAULT, false));
                    }
                } catch (Exception e) {
                    if (editor == null) {
                        editor = preferences.edit();
                    }
                    editor.remove(stored.getKey());
                }
            }
            if (editor != null) {
                editor.apply();
            }
            diskLoaded = true;
        }
    }

    private static void flush() {
        OrbitConfig config = Orbit.config();
        int limit = config != null ? config.lookupMaxIds : 1;
        ArrayList<Long> batch = new ArrayList<>();
        synchronized (pending) {
            flushScheduled = false;
            Iterator<Long> iterator = pending.iterator();
            while (iterator.hasNext() && batch.size() < limit) {
                Long id = iterator.next();
                iterator.remove();
                batch.add(id);
            }
            inFlight.addAll(batch);
            if (!pending.isEmpty()) {
                flushScheduled = true;
                AndroidUtilities.runOnUIThread(ExtraBadgesController::flush, BATCH_DELAY);
            }
        }
        if (batch.isEmpty()) {
            return;
        }
        Orbit.execute(() -> {
            try {
                // Both could be switched off while the batch was waiting
                JsonObject users = isEnabled() ? OrbitLookup.load(batch) : null;
                if (users == null) {
                    failedAt = System.currentTimeMillis();
                } else if (isEnabled()) {
                    applyLookup(batch, users);
                }
            } catch (Exception e) {
                FileLog.e(e);
            } finally {
                finish(batch);
            }
        });
    }

    private static void finish(ArrayList<Long> batch) {
        synchronized (pending) {
            inFlight.removeAll(batch);
        }
    }

    private static void applyLookup(ArrayList<Long> batch, JsonObject users) {
        long now = System.currentTimeMillis();
        boolean badges = showsBadges();
        boolean marks = showsMarks();
        SharedPreferences.Editor editor = usersPrefs().edit();
        // Ids missing from the response have neither a mark nor a badge
        for (Long id : batch) {
            JsonElement user = users.get(String.valueOf(id));
            BadgeDTO badge = null;
            boolean isClient = false;
            if (user instanceof JsonObject) {
                isClient = marks && OrbitLookup.isClient((JsonObject) user);
                long emojiId = badges ? OrbitLookup.badgeEmojiId((JsonObject) user) : 0;
                if (emojiId > 0) {
                    badge = new BadgeDTO(emojiId, OrbitLookup.badgeDescription((JsonObject) user));
                }
            }
            entries.put(id, new Entry(now, isClient));
            BadgesController.INSTANCE.getApiBadgeSource().put(id, badge != null ? new BadgeInfo(badge, ProfileStatus.DEFAULT, false) : null);
            try {
                JSONObject stored = new JSONObject().put("t", now).put("c", isClient);
                if (badge != null) {
                    stored.put("e", badge.getDocumentId()).put("d", badge.getText());
                }
                editor.putString(String.valueOf(id), stored.toString());
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
        editor.apply();
        AndroidUtilities.runOnUIThread(() -> NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.extraBadgesDidLoad, batch));
    }
}
