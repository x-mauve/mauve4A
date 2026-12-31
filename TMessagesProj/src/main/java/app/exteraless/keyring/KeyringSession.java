package app.exteraless.keyring;

/** Holds the vault key while a confirmation lasts. Thread safe. */
final class KeyringSession {

    private final KeyringClock clock;

    private VaultKey key;
    private long openedAt;
    private long duration;

    KeyringSession(KeyringClock clock) {
        this.clock = clock;
    }

    /** Keeps a copy, or nothing with {@link KeyringConfirm#EVERY_TIME}. */
    synchronized void opened(VaultKey key, KeyringConfirm confirm) {
        close();
        if (confirm.duration > 0) {
            this.key = key.copy();
            openedAt = clock.elapsed();
            duration = confirm.duration;
        }
    }

    /** A copy, null when the time is over. */
    synchronized VaultKey take() {
        return isOpen() ? key.copy() : null;
    }

    synchronized boolean isOpen() {
        // Not compared with a deadline: the one of "until restart" would overflow
        if (key != null && clock.elapsed() - openedAt >= duration) {
            close();
        }
        return key != null;
    }

    synchronized void close() {
        if (key != null) {
            key.close();
            key = null;
        }
    }

    /** The array itself, for the tests of wiping. */
    synchronized byte[] kept() {
        return key == null ? null : key.bytes();
    }
}
