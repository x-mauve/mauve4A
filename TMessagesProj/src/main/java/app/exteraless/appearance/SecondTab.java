package app.exteraless.appearance;

import org.telegram.messenger.NotificationCenter;

import app.exteraless.orbit.Orbit;
import xyz.nextalone.nagram.NaConfig;

/** What the second place of the bottom bar shows. */
public enum SecondTab {
    FEED,
    ORBIT,
    CONTACTS,
    /** The place is gone, and the tabs after it move one to the left. */
    NONE;

    private static final int POSITION = 1;

    static SecondTab resolve(boolean feedShown, boolean hidden, boolean orbitPreferred, boolean orbitConfigured) {
        if (feedShown) {
            return FEED;
        }
        if (hidden) {
            return NONE;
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
        return resolve(AppearanceConfig.showFeedTab(), isHidden(), AppearanceConfig.orbitTab(), Orbit.isConfigured());
    }

    /** What the person picked, even while Feed takes the place. */
    public static SecondTab chosen() {
        return resolve(false, isHidden(), AppearanceConfig.orbitTab(), Orbit.isConfigured());
    }

    public static void choose(SecondTab tab) {
        if (tab == FEED) {
            throw new IllegalArgumentException("Feed has its own switch");
        }
        // Hiding keeps the last pick between Orbit and Contacts
        if (tab != NONE) {
            AppearanceConfig.orbitTab.setConfigBool(tab == ORBIT);
        }
        NaConfig.INSTANCE.getMainTabsHideContacts().setConfigBool(tab == NONE);
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.secondTabDidChange);
    }

    private static boolean isHidden() {
        return NaConfig.INSTANCE.getMainTabsHideContacts().Bool();
    }
}
