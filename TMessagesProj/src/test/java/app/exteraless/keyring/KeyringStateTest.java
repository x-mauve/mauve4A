package app.exteraless.keyring;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class KeyringStateTest {

    @Test
    public void warnsByTheSpec() {
        assertEquals(KeyringWarning.NO_SCREEN_LOCK, Keyring.warning(false, false, false));
        assertEquals(KeyringWarning.NONE, Keyring.warning(false, false, true));
        assertEquals(KeyringWarning.LOCK_REMOVED, Keyring.warning(false, true, false));
        assertEquals(KeyringWarning.SAVE_AGAIN, Keyring.warning(false, true, true));
        // Also without a screen lock: a master password needs none
        for (boolean lost : new boolean[]{false, true}) {
            for (boolean lockSet : new boolean[]{false, true}) {
                assertEquals(KeyringWarning.NONE, Keyring.warning(true, lost, lockSet));
            }
        }
    }
}
