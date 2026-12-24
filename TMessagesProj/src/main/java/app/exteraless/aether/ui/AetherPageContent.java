package app.exteraless.aether.ui;

import org.telegram.messenger.R;

import app.exteraless.aether.AetherFailure;
import app.exteraless.aether.AetherState;

/** What the page shows in a state. Every field that is a resource is 0 for none. */
final class AetherPageContent {

    enum Action {
        /** Also "Try again" and "Connect again". */
        CONNECT,
        OPEN_BOT,
        GET_UPDATE
    }

    final int title;
    final int text;
    final int badge;
    final boolean redBadge;
    final boolean loading;
    final int mainButton;
    final Action mainAction;
    final int secondButton;
    final Action secondAction;
    final int note;

    private AetherPageContent(Builder builder) {
        title = builder.title;
        text = builder.text;
        badge = builder.badge;
        redBadge = builder.redBadge;
        loading = builder.loading;
        mainButton = builder.mainButton;
        mainAction = builder.mainAction;
        secondButton = builder.secondButton;
        secondAction = builder.secondAction;
        note = builder.note;
    }

    /**
     * Null for the states that have a screen of their own.
     *
     * @param failure the reason of {@link AetherState#FAILED}, null when it isn't known
     */
    static AetherPageContent of(AetherState state, AetherFailure failure) {
        switch (state) {
            case NOT_CONNECTED:
                return new Builder(R.string.OEAether, R.string.OEAetherPitch)
                        .main(R.string.OEAetherConnect, Action.CONNECT)
                        .note(R.string.OEAetherConnectNote).build();
            case CONNECTING:
                return new Builder(R.string.OEAetherConnecting, R.string.OEAetherConnectingText).loading().build();
            case FAILED:
                return new Builder(R.string.OEAetherFailed, textOf(failure))
                        .redBadge(R.drawable.aether_warning_24)
                        .main(R.string.OEAetherTryAgain, Action.CONNECT).build();
            case BOT_BLOCKED:
                return new Builder(R.string.OEAetherBotBlocked, R.string.OEAetherBotBlockedText)
                        .badge(R.drawable.aether_blocked_24)
                        .main(R.string.OEAetherOpenBot, Action.OPEN_BOT)
                        .second(R.string.OEAetherTryAgain, Action.CONNECT).build();
            case UPDATE_NEEDED:
                return new Builder(R.string.OEAetherUpdate, R.string.OEAetherUpdateText)
                        .badge(R.drawable.aether_update_24)
                        .main(R.string.OEAetherGetUpdate, Action.GET_UPDATE)
                        .note(R.string.OEAetherStayNote).build();
            case NO_ACCOUNT:
                return new Builder(R.string.OEAetherNoAccount, R.string.OEAetherNoAccountText)
                        .badge(R.drawable.aether_info_24)
                        .main(R.string.OEAetherOpenBot, Action.OPEN_BOT)
                        .second(R.string.OEAetherTryAgain, Action.CONNECT).build();
            case NO_CONNECTION:
                return new Builder(R.string.OEAetherNoBusiness, R.string.OEAetherNoBusinessText)
                        .badge(R.drawable.aether_unlink_24)
                        .main(R.string.OEAetherOpenBot, Action.OPEN_BOT)
                        .note(R.string.OEAetherStayNote).build();
            case BLOCKED:
                return new Builder(R.string.OEAetherBlocked, R.string.OEAetherBlockedText)
                        .redBadge(R.drawable.aether_lock_24)
                        .main(R.string.OEAetherOpenBot, Action.OPEN_BOT)
                        .note(R.string.OEAetherStayNote).build();
            case REVOKED:
                return new Builder(R.string.OEAetherRevoked, R.string.OEAetherRevokedText)
                        .badge(R.drawable.aether_unlink_24)
                        .main(R.string.OEAetherConnectAgain, Action.CONNECT)
                        .note(R.string.OEAetherStayNote).build();
            default:
                return null;
        }
    }

    private static int textOf(AetherFailure failure) {
        if (failure == AetherFailure.EXPIRED) {
            return R.string.OEAetherFailedExpired;
        }
        return failure == AetherFailure.NOT_DELIVERED ? R.string.OEAetherFailedNotDelivered : R.string.OEAetherFailedUnreachable;
    }

    private static final class Builder {

        private final int title;
        private final int text;
        private int badge;
        private boolean redBadge;
        private boolean loading;
        private int mainButton;
        private Action mainAction;
        private int secondButton;
        private Action secondAction;
        private int note;

        Builder(int title, int text) {
            this.title = title;
            this.text = text;
        }

        Builder badge(int icon) {
            badge = icon;
            return this;
        }

        Builder redBadge(int icon) {
            redBadge = true;
            return badge(icon);
        }

        Builder loading() {
            loading = true;
            return this;
        }

        Builder main(int button, Action action) {
            mainButton = button;
            mainAction = action;
            return this;
        }

        Builder second(int button, Action action) {
            secondButton = button;
            secondAction = action;
            return this;
        }

        Builder note(int text) {
            note = text;
            return this;
        }

        AetherPageContent build() {
            return new AetherPageContent(this);
        }
    }
}
