package app.exteraless.appearance;

import com.google.gson.JsonObject;

import org.telegram.messenger.NotificationCenter;

import app.exteraless.aether.Aether;
import app.exteraless.keyring.Keyring;
import app.exteraless.orbit.Orbit;
import xyz.nextalone.nagram.NaConfig;

/** What the second place of the bottom bar shows. */
public enum SecondTab {
    FEED,
    ORBIT,
    AETHER,
    KEYRING,
    CONTACTS,
    /** The place is gone, and the tabs after it move one to the left. */
    NONE;

    private static final int POSITION = 1;

    static SecondTab resolve(boolean feedShown, boolean hidden, boolean keyringPreferred, boolean keyringConfigured,
                             boolean aetherPreferred, boolean aetherConfigured,
                             boolean orbitPreferred, boolean orbitConfigured) {
        if (feedShown) {
            return FEED;
        }
        if (hidden) {
            return NONE;
        }
        if (keyringPreferred && keyringConfigured) {
            return KEYRING;
        }
        if (aetherPreferred && aetherConfigured) {
            return AETHER;
        }
        return orbitPreferred && orbitConfigured ? ORBIT : CONTACTS;
    }

    /** Where the tab open at {@code position} is after the second place came, went or stayed. */
    public static int positionAfter(int position, boolean hadPlace, boolean hasPlace) {
        if (hadPlace && !hasPlace && position >= POSITION) {
            return position - 1;
        }
        if (!hadPlace && hasPlace && position >= POSITION) {
            return position + 1;
        }
        return position;
    }

    /** Never asks what the Orbit server allows: an outage must not move the tab. */
    public static SecondTab current() {
        return resolve(AppearanceConfig.showFeedTab());
    }

    /** What the person picked, even while Feed takes the place. */
    public static SecondTab chosen() {
        return resolve(false);
    }

    private static SecondTab resolve(boolean feedShown) {
        return resolve(feedShown, isHidden(), AppearanceConfig.keyringTab(), Keyring.isAvailable(),
                AppearanceConfig.aetherTab(), Aether.isConfigured(),
                AppearanceConfig.orbitTab(), Orbit.isConfigured());
    }

    public static void choose(SecondTab tab) {
        if (tab == FEED) {
            throw new IllegalArgumentException("Feed has its own switch");
        }
        // Hiding keeps the last pick
        if (tab != NONE) {
            AppearanceConfig.keyringTab.setConfigBool(tab == KEYRING);
        }
        // Keyring keeps the pick before it, for a build without it
        if (tab != NONE && tab != KEYRING) {
            AppearanceConfig.aetherTab.setConfigBool(tab == AETHER);
        }
        // Aether keeps the pick between Orbit and Contacts, for a build without it
        if (tab == ORBIT || tab == CONTACTS) {
            AppearanceConfig.orbitTab.setConfigBool(tab == ORBIT);
        }
        NaConfig.INSTANCE.getMainTabsHideContacts().setConfigBool(tab == NONE);
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.secondTabDidChange);
    }

    /**
     * Whether importing these settings has to drop the pick of Aether. A backup without the key was made when
     * something else stood in the tab, and the import leaves alone what a backup doesn't name.
     */
    public static boolean replacesAether(JsonObject backup) {
        return backup.has("OEAppearanceOrbitTab") && !backup.has("OEAppearanceAetherTab");
    }

    /** Like {@link #replacesAether}. A backup may hold the pick of Aether alone, without the Orbit key. */
    public static boolean replacesKeyring(JsonObject backup) {
        return (backup.has("OEAppearanceOrbitTab") || backup.has("OEAppearanceAetherTab"))
                && !backup.has("OEAppearanceKeyringTab");
    }

    private static boolean isHidden() {
        return NaConfig.INSTANCE.getMainTabsHideContacts().Bool();
    }
}
