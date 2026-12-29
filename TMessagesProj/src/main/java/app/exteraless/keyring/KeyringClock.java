package app.exteraless.keyring;

/** {@code SystemClock.elapsedRealtime()}, which changing the time of the phone doesn't move. */
interface KeyringClock {
    long elapsed();
}
