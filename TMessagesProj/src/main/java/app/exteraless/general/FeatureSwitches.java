package app.exteraless.general;

import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;

import app.exteraless.glyph.GlyphController;
import app.exteraless.icons.IconPackManager;
import app.exteraless.orbit.OrbitFeatures;
import app.exteraless.pillstack.PillStackEvents;
import app.exteraless.plugins.PluginsController;
import app.exteraless.proxy.ProxyPingController;

/**
 * Tells features that keep running or stay on the screen that Orbit switched them.
 * The rest ask {@link OrbitFeatures} every time and need no push.
 */
public final class FeatureSwitches {

    private static final String[] WATCHED = {
            OrbitFeatures.FEED,
            OrbitFeatures.GLYPH,
            OrbitFeatures.ICON_PACKS,
            OrbitFeatures.PILLSTACK,
            OrbitFeatures.PILLSTACK_EXCHANGE_RATES,
            OrbitFeatures.PLUGINS,
            OrbitFeatures.PROXY_PING,
    };

    // UI thread only
    private static boolean[] applied;

    private FeatureSwitches() {
    }

    /** Remembers what the app started with and follows the config from here on. */
    public static void init() {
        if (applied != null) {
            return;
        }
        applied = current();
        NotificationCenter.getGlobalInstance().addObserver((id, account, args) -> onConfigChanged(), NotificationCenter.orbitConfigDidLoad);
    }

    private static boolean[] current() {
        boolean[] result = new boolean[WATCHED.length];
        for (int i = 0; i < result.length; i++) {
            result[i] = OrbitFeatures.isEnabled(WATCHED[i]);
        }
        return result;
    }

    private static void onConfigChanged() {
        boolean[] before = applied;
        applied = current();
        for (int i = 0; i < before.length; i++) {
            if (before[i] != applied[i]) {
                apply(WATCHED[i], applied[i]);
            }
        }
    }

    private static void apply(String feature, boolean enabled) {
        switch (feature) {
            case OrbitFeatures.FEED:
                for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
                    NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.feedTabVisibleToggled);
                }
                break;
            case OrbitFeatures.GLYPH:
                if (enabled) {
                    GlyphController.getInstance().init();
                }
                break;
            case OrbitFeatures.ICON_PACKS:
                IconPackManager.getInstance().reload();
                break;
            case OrbitFeatures.PILLSTACK:
            case OrbitFeatures.PILLSTACK_EXCHANGE_RATES:
                PillStackEvents.notifyLayoutChanged();
                break;
            case OrbitFeatures.PLUGINS:
                PluginsController.getInstance().onAvailabilityChanged();
                break;
            case OrbitFeatures.PROXY_PING:
                if (enabled) {
                    ProxyPingController.restart();
                }
                break;
        }
    }
}
