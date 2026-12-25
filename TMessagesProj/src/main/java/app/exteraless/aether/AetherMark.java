package app.exteraless.aether;

import org.telegram.ui.ActionBar.Theme;

import xyz.nextalone.nagram.NaConfig;

/** The color of the mark on deleted messages. What was picked before it could be chosen like this stays. */
public final class AetherMark {

    public static final int UNSET = 0;
    public static final int ACCENT = 1;
    public static final int RED = 2;
    public static final int GRAY = 3;
    public static final int OWN = 4;

    private AetherMark() {
    }

    /**
     * @param choice the stored one
     * @param own    the color that the person has picked at some time, 0 for none
     */
    static int resolve(int choice, int own) {
        switch (choice) {
            case ACCENT:
            case RED:
            case GRAY:
                return choice;
            default:
                return own != 0 ? OWN : ACCENT;
        }
    }

    public static int choice() {
        return resolve(NaConfig.INSTANCE.getAetherMarkColor().Int(), own());
    }

    /** The color that the person has picked, 0 for none. It stays while another choice is made. */
    public static int own() {
        return NaConfig.INSTANCE.getDeletedMarkColor().Int();
    }

    /** @param own counts only for {@link #OWN} */
    public static void choose(int choice, int own) {
        if (choice == OWN) {
            // Older versions of mauve know this key alone
            NaConfig.INSTANCE.getDeletedMarkColor().setConfigInt(own);
        }
        NaConfig.INSTANCE.getAetherMarkColor().setConfigInt(choice);
    }

    /** 0 for the color of the time. */
    public static int color(boolean out, Theme.ResourcesProvider resourcesProvider) {
        switch (choice()) {
            case ACCENT:
                return Theme.getColor(out ? Theme.key_chat_messageLinkOut : Theme.key_chat_messageLinkIn, resourcesProvider);
            case RED:
                return Theme.getColor(Theme.key_text_RedRegular, resourcesProvider);
            case OWN:
                return own();
            default:
                return 0;
        }
    }
}
