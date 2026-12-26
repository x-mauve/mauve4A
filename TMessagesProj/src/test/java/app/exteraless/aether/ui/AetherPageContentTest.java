package app.exteraless.aether.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;
import org.telegram.messenger.R;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

import app.exteraless.aether.AetherFailure;
import app.exteraless.aether.AetherState;
import app.exteraless.aether.ui.AetherPageContent.Action;

public class AetherPageContentTest {

    @Test
    public void notConnected() {
        AetherPageContent content = of(AetherState.NOT_CONNECTED);
        checkTexts(content, R.string.OEAether, R.string.OEAetherPitch, R.string.OEAetherConnectNote);
        checkBadge(content, 0, false);
        checkButtons(content, R.string.OEAetherConnect, Action.CONNECT, 0, null);
    }

    @Test
    public void connecting() {
        AetherPageContent content = of(AetherState.CONNECTING);
        checkTexts(content, R.string.OEAetherConnecting, R.string.OEAetherConnectingText, 0);
        checkBadge(content, 0, false);
        checkButtons(content, 0, null, 0, null);
    }

    @Test
    public void failed() {
        AetherPageContent content = AetherPageContent.of(AetherState.FAILED, AetherFailure.EXPIRED);
        checkTexts(content, R.string.OEAetherFailed, R.string.OEAetherFailedExpired, 0);
        checkBadge(content, R.drawable.aether_warning_24, true);
        checkButtons(content, R.string.OEAetherTryAgain, Action.CONNECT, 0, null);
    }

    @Test
    public void botBlocked() {
        AetherPageContent content = of(AetherState.BOT_BLOCKED);
        checkTexts(content, R.string.OEAetherBotBlocked, R.string.OEAetherBotBlockedText, 0);
        checkBadge(content, R.drawable.aether_blocked_24, false);
        checkButtons(content, R.string.OEAetherOpenBot, Action.OPEN_BOT, R.string.OEAetherTryAgain, Action.CONNECT);
    }

    @Test
    public void noAccount() {
        AetherPageContent content = of(AetherState.NO_ACCOUNT);
        checkTexts(content, R.string.OEAetherNoAccount, R.string.OEAetherNoAccountText, 0);
        checkBadge(content, R.drawable.aether_info_24, false);
        checkButtons(content, R.string.OEAetherOpenBot, Action.OPEN_BOT, R.string.OEAetherTryAgain, Action.CONNECT);
    }

    @Test
    public void noConnection() {
        AetherPageContent content = of(AetherState.NO_CONNECTION);
        checkTexts(content, R.string.OEAetherNoBusiness, R.string.OEAetherNoBusinessText, R.string.OEAetherStayNote);
        checkBadge(content, R.drawable.aether_unlink_24, false);
        checkButtons(content, R.string.OEAetherOpenBot, Action.OPEN_BOT, 0, null);
    }

    @Test
    public void blocked() {
        AetherPageContent content = of(AetherState.BLOCKED);
        checkTexts(content, R.string.OEAetherBlocked, R.string.OEAetherBlockedText, R.string.OEAetherStayNote);
        checkBadge(content, R.drawable.aether_lock_24, true);
        checkButtons(content, R.string.OEAetherOpenBot, Action.OPEN_BOT, 0, null);
    }

    @Test
    public void revoked() {
        AetherPageContent content = of(AetherState.REVOKED);
        checkTexts(content, R.string.OEAetherRevoked, R.string.OEAetherRevokedText, R.string.OEAetherStayNote);
        checkBadge(content, R.drawable.aether_unlink_24, false);
        checkButtons(content, R.string.OEAetherConnectAgain, Action.CONNECT, 0, null);
    }

    @Test
    public void updateNeeded() {
        AetherPageContent content = of(AetherState.UPDATE_NEEDED);
        checkTexts(content, R.string.OEAetherUpdate, R.string.OEAetherUpdateText, R.string.OEAetherStayNote);
        checkBadge(content, R.drawable.aether_update_24, false);
        checkButtons(content, R.string.OEAetherGetUpdate, Action.GET_UPDATE, 0, null);
    }

    @Test
    public void connectedAndDeviceLimitHaveTheirOwnScreens() {
        assertNull(of(AetherState.CONNECTED));
        assertNull(of(AetherState.DEVICE_LIMIT));
    }

    @Test
    public void everyStateHasATitle() {
        for (AetherState state : statesWithContent()) {
            assertNotEquals(state.name(), 0, of(state).title);
            assertNotEquals(state.name(), 0, of(state).text);
        }
    }

    @Test
    public void failuresHaveTheirOwnTexts() {
        Set<Integer> texts = new HashSet<>();
        for (AetherFailure failure : AetherFailure.values()) {
            texts.add(AetherPageContent.of(AetherState.FAILED, failure).text);
        }
        assertEquals(AetherFailure.values().length, texts.size());
        assertEquals(R.string.OEAetherFailedUnreachable, AetherPageContent.of(AetherState.FAILED, AetherFailure.UNREACHABLE).text);
        assertEquals(R.string.OEAetherFailedNotDelivered, AetherPageContent.of(AetherState.FAILED, AetherFailure.NOT_DELIVERED).text);
        // The reason isn't stored, so it may be gone
        assertEquals(R.string.OEAetherFailedUnreachable, AetherPageContent.of(AetherState.FAILED, null).text);
    }

    @Test
    public void onlyErrorsAreRed() {
        for (AetherState state : statesWithContent()) {
            assertEquals(state.name(), state == AetherState.FAILED || state == AetherState.BLOCKED, of(state).redBadge);
        }
    }

    @Test
    public void onlyConnectingIsLoading() {
        for (AetherState state : statesWithContent()) {
            assertEquals(state.name(), state == AetherState.CONNECTING, of(state).loading);
        }
    }

    private static Set<AetherState> statesWithContent() {
        return EnumSet.complementOf(EnumSet.of(AetherState.CONNECTED, AetherState.DEVICE_LIMIT));
    }

    private static AetherPageContent of(AetherState state) {
        return AetherPageContent.of(state, state == AetherState.FAILED ? AetherFailure.EXPIRED : null);
    }

    private static void checkTexts(AetherPageContent content, int title, int text, int note) {
        assertEquals(title, content.title);
        assertEquals(text, content.text);
        assertEquals(note, content.note);
    }

    private static void checkBadge(AetherPageContent content, int badge, boolean red) {
        assertEquals(badge, content.badge);
        assertEquals(red, content.redBadge);
    }

    private static void checkButtons(AetherPageContent content, int main, Action mainAction, int second, Action secondAction) {
        assertEquals(main, content.mainButton);
        assertEquals(mainAction, content.mainAction);
        assertEquals(second, content.secondButton);
        assertEquals(secondAction, content.secondAction);
    }
}
