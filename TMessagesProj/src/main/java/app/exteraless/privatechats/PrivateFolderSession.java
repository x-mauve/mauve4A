package app.exteraless.privatechats;

import java.util.function.LongSupplier;

/** Which private folder is open, and how long it may stay open without touches. */
final class PrivateFolderSession {

    static final long IDLE_TIMEOUT_MS = 5 * 60_000;

    private final LongSupplier clock;

    // Written on the UI thread, read on any
    private volatile String folderId;
    private volatile long lastTouch;

    /** The clock has to count the time the phone is asleep. */
    PrivateFolderSession(LongSupplier clock) {
        this.clock = clock;
    }

    void open(String folderId) {
        lastTouch = clock.getAsLong();
        this.folderId = folderId;
    }

    void close() {
        folderId = null;
    }

    /** Null when no folder is open. */
    String openFolderId() {
        return folderId;
    }

    void touch() {
        lastTouch = clock.getAsLong();
    }

    /**
     * Milliseconds left, 0 when the folder has to close now. Something playing in
     * the folder (busy) counts as a touch.
     */
    long idleTimeLeft(boolean busy) {
        if (folderId == null) {
            return 0;
        }
        if (busy) {
            touch();
        }
        return Math.max(0, lastTouch + IDLE_TIMEOUT_MS - clock.getAsLong());
    }
}
