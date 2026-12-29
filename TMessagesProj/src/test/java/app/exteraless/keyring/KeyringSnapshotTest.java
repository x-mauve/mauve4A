package app.exteraless.keyring;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class KeyringSnapshotTest {

    @Test
    public void hasPhrasesLooksAtEveryAccount() {
        assertFalse(snapshot(account(1, false), account(2, false)).hasPhrases());
        assertTrue(snapshot(account(1, false), account(2, false), account(3, true)).hasPhrases());
        assertTrue(snapshot(account(1, true)).hasPhrases());
    }

    private static KeyringSnapshot.Account account(int account, boolean saved) {
        return new KeyringSnapshot.Account(account, account, saved, KeyringMode.ASK, 0, 0);
    }

    private static KeyringSnapshot snapshot(KeyringSnapshot.Account current, KeyringSnapshot.Account... others) {
        return new KeyringSnapshot(current, others.length == 0 ? Collections.emptyList() : Arrays.asList(others),
                false, KeyringConfirm.EVERY_TIME, KeyringProtection.NONE, KeyringWarning.NONE, 0);
    }
}
