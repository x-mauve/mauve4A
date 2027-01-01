package app.exteraless.keyring.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

import app.exteraless.keyring.KeyringConfirm;
import app.exteraless.keyring.KeyringMode;
import app.exteraless.keyring.KeyringProtection;
import app.exteraless.keyring.KeyringSnapshot;
import app.exteraless.keyring.KeyringWarning;
import app.exteraless.keyring.ui.KeyringPageRows.Buttons;
import app.exteraless.keyring.ui.KeyringPageRows.Hero;

public class KeyringPageRowsTest {

    private static final KeyringSnapshot.Account SAVED = account(1, true, 0);
    private static final KeyringSnapshot.Account REJECTED = account(1, true, 1000);
    private static final KeyringSnapshot.Account NONE = account(1, false, 0);
    private static final KeyringSnapshot.Account WORK = account(2, true, 0);
    private static final KeyringSnapshot.Account TESTS = account(3, false, 0);

    @Test
    public void main() {
        assertEquals(new KeyringPageRows(Hero.SAVED, Buttons.SHOW_AND_REPLACE, true, true, false,
                false, true, true, true, true, KeyringWarning.NONE, true, true), rows(SAVED, WORK, TESTS));
    }

    @Test
    public void paused() {
        KeyringPageRows rows = KeyringPageRows.of(snapshot(true, KeyringWarning.NONE, SAVED, WORK, TESTS));
        assertEquals(new KeyringPageRows(Hero.PAUSED, Buttons.SHOW_AND_REPLACE, true, false, false,
                false, true, true, true, true, KeyringWarning.NONE, true, true), rows);
    }

    @Test
    public void currentEmpty() {
        assertEquals(new KeyringPageRows(Hero.NO_PHRASE, Buttons.ADD, false, false, false,
                false, true, true, true, true, KeyringWarning.NONE, true, true), rows(NONE, WORK, TESTS));
    }

    @Test
    public void rejected() {
        assertEquals(new KeyringPageRows(Hero.REJECTED, Buttons.SHOW_AND_NEW, false, false, true,
                false, true, true, true, true, KeyringWarning.NONE, true, true), rows(REJECTED, WORK, TESTS));
    }

    @Test
    public void empty() {
        assertEquals(new KeyringPageRows(Hero.EMPTY, Buttons.ADD, false, false, false,
                true, false, false, false, false, KeyringWarning.NONE, false, false), rows(NONE));
    }

    @Test
    public void noLock() {
        KeyringPageRows rows = KeyringPageRows.of(snapshot(false, KeyringWarning.LOCK_REMOVED,
                NONE, account(2, false, 0), TESTS));
        assertEquals(new KeyringPageRows(Hero.PROTECT_FIRST, Buttons.ADD_OFF, false, false, false,
                false, true, false, false, true, KeyringWarning.LOCK_REMOVED, false, false), rows);
    }

    @Test
    public void neverHadALock() {
        KeyringPageRows rows = KeyringPageRows.of(snapshot(false, KeyringWarning.NO_SCREEN_LOCK, NONE));
        assertEquals(Hero.PROTECT_FIRST, rows.hero());
        assertEquals(Buttons.ADD_OFF, rows.buttons());
        assertFalse(rows.pitch());
    }

    @Test
    public void oneAccountHasNoOthers() {
        assertFalse(rows(SAVED).others());
        assertFalse(rows(SAVED).secondKey());
        assertFalse(rows(SAVED).thirdKey());
    }

    @Test
    public void theSecondKeyIsAnotherSavedAccount() {
        assertTrue(rows(SAVED, TESTS, WORK).secondKey());
        assertFalse(rows(SAVED, TESTS).secondKey());
    }

    @Test
    public void theThirdKeyIsAnAccountWithoutAPhrase() {
        assertTrue(rows(SAVED, TESTS).thirdKey());
        assertFalse(rows(SAVED, WORK).thirdKey());
        // The current account has its own key
        assertFalse(rows(NONE, WORK).thirdKey());
    }

    @Test
    public void saveAgainLetsAdd() {
        KeyringPageRows rows = KeyringPageRows.of(snapshot(false, KeyringWarning.SAVE_AGAIN, NONE));
        assertEquals(KeyringWarning.SAVE_AGAIN, rows.warning());
        assertEquals(Buttons.ADD, rows.buttons());
    }

    @Test
    public void pausedWithoutAPhraseIsNoPhrase() {
        KeyringPageRows rows = KeyringPageRows.of(snapshot(true, KeyringWarning.NONE, NONE, WORK));
        assertEquals(Hero.NO_PHRASE, rows.hero());
        assertEquals(Buttons.ADD, rows.buttons());
    }

    @Test
    public void pausedWinsOverRejected() {
        KeyringPageRows rows = KeyringPageRows.of(snapshot(true, KeyringWarning.NONE, REJECTED));
        assertEquals(Hero.PAUSED, rows.hero());
        assertFalse(rows.rejectedNote());
    }

    private static KeyringPageRows rows(KeyringSnapshot.Account current, KeyringSnapshot.Account... others) {
        return KeyringPageRows.of(snapshot(false, KeyringWarning.NONE, current, others));
    }

    private static KeyringSnapshot snapshot(boolean paused, KeyringWarning warning, KeyringSnapshot.Account current,
                                            KeyringSnapshot.Account... others) {
        return new KeyringSnapshot(current, Arrays.asList(others), paused, KeyringConfirm.EVERY_TIME,
                KeyringProtection.NONE, warning, 0);
    }

    private static KeyringSnapshot.Account account(int account, boolean saved, long rejectedAt) {
        return new KeyringSnapshot.Account(account, account, saved, KeyringMode.ASK, rejectedAt, 0);
    }
}
