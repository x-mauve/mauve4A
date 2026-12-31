package app.exteraless.keyring;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.security.SecureRandom;

public class KeyringSessionTest {

    private long now = 1_000_000;
    private final KeyringSession session = new KeyringSession(() -> now);
    private final VaultKey key = VaultKey.random(new SecureRandom());

    @Test
    public void everyTimeKeepsNothing() {
        session.opened(key, KeyringConfirm.EVERY_TIME);
        assertClosed();
        // An earlier confirmation doesn't outlast it either
        session.opened(key, KeyringConfirm.HOUR);
        byte[] kept = session.kept();
        session.opened(key, KeyringConfirm.EVERY_TIME);
        assertClosed();
        assertArrayEquals(new byte[32], kept);
    }

    @Test
    public void lastsExactlyTheChosenTime() {
        for (KeyringConfirm confirm : KeyringConfirm.values()) {
            if (confirm == KeyringConfirm.EVERY_TIME || confirm == KeyringConfirm.UNTIL_RESTART) {
                continue;
            }
            session.opened(key, confirm);
            now += confirm.duration - 1;
            assertOpen();
            now++;
            assertClosed();
        }
        assertEquals(60_000, KeyringConfirm.MINUTE.duration);
    }

    @Test
    public void untilRestartNeverEnds() {
        session.opened(key, KeyringConfirm.UNTIL_RESTART);
        assertOpen();
        now += 100L * 365 * 24 * 3_600_000;
        assertOpen();
    }

    @Test
    public void usingItDoesntMakeItLonger() {
        session.opened(key, KeyringConfirm.MINUTE);
        now += 59_999;
        assertOpen();
        now++;
        assertClosed();
    }

    @Test
    public void aNewConfirmationStartsTheTimeAgain() {
        session.opened(key, KeyringConfirm.MINUTE);
        now += 59_999;
        session.opened(key, KeyringConfirm.MINUTE);
        now += 59_999;
        assertOpen();
        now++;
        assertClosed();
    }

    @Test
    public void closingWipesTheKey() {
        session.opened(key, KeyringConfirm.UNTIL_RESTART);
        byte[] kept = session.kept();
        assertArrayEquals(key.bytes(), kept);
        session.close();
        assertArrayEquals(new byte[32], kept);
        assertClosed();
        session.close();
    }

    @Test
    public void findingTheTimeOverWipesTheKey() {
        session.opened(key, KeyringConfirm.MINUTE);
        byte[] kept = session.kept();
        now += 60_000;
        assertFalse(session.isOpen());
        assertArrayEquals(new byte[32], kept);

        session.opened(key, KeyringConfirm.MINUTE);
        kept = session.kept();
        now += 60_000;
        assertNull(session.take());
        assertArrayEquals(new byte[32], kept);
    }

    @Test
    public void theCopyOutlivesTheSession() {
        byte[] expected = key.bytes().clone();
        session.opened(key, KeyringConfirm.MINUTE);
        key.close();
        VaultKey copy = session.take();
        session.close();
        assertArrayEquals(expected, copy.bytes());
    }

    private void assertOpen() {
        assertTrue(session.isOpen());
        try (VaultKey copy = session.take()) {
            assertNotNull(copy);
            assertArrayEquals(key.bytes(), copy.bytes());
        }
    }

    private void assertClosed() {
        assertFalse(session.isOpen());
        assertNull(session.take());
        assertNull(session.kept());
    }
}
