package app.exteraless.aether;

/** Decides when the feed of an account is read. Times are milliseconds of a clock that never goes back. */
final class AetherSyncSchedule {

    enum Reason {
        START, RESUME, CONNECTED, NETWORK, TIMER,
        /** Telegram has reported a deletion. */
        DELETED,
        /** The person asked for it. */
        TAP
    }

    static final long NEVER = -1;

    private static final long REGULAR = 15 * 60_000;
    /** The next pass of a feed that didn't fit into one. */
    private static final long GOING_ON = 5_000;
    /** Before every next try, the last one repeats. */
    private static final long[] PAUSES = {30_000, 2 * 60_000, 10 * 60_000, 60 * 60_000};
    /** The server hears of a deletion about when this phone does, and needs a moment to write it down. */
    private static final long AFTER_DELETION = 3_000;
    private static final long SECOND_LOOK = 15_000;
    private static final long BETWEEN_TAPS = 10_000;
    private static final long BETWEEN_RETURNS = 60_000;

    private static final long LONG_AGO = Long.MIN_VALUE / 2;

    private int failures;
    private boolean networkFailed;
    /** Until then nothing is asked: the server has said so. */
    private long forbiddenUntil = LONG_AGO;
    /** The end of the pause after a failure. */
    private long pausedUntil = LONG_AGO;
    private long finishedAt = LONG_AGO;
    private long tappedAt = LONG_AGO;
    private boolean lookedAgain;

    /** How long to wait before a pass, {@link #NEVER} for none. */
    long delay(Reason reason, long now) {
        if (now < forbiddenUntil) {
            return forbiddenUntil - now;
        }
        boolean failed = failures > 0;
        long pause = Math.max(0, pausedUntil - now);
        long sinceLast = now - finishedAt;
        switch (reason) {
            case CONNECTED:
                return 0;
            case TAP:
                if (now - tappedAt < BETWEEN_TAPS) {
                    return NEVER;
                }
                tappedAt = now;
                return 0;
            case NETWORK:
                if (networkFailed) {
                    return 0;
                }
                return failed ? pause : sinceLast < BETWEEN_RETURNS ? NEVER : 0;
            case START:
            case RESUME:
                if (failed) {
                    // Whoever opens the app doesn't have to wait for an hour
                    return Math.min(pause, Math.max(0, BETWEEN_RETURNS - sinceLast));
                }
                return sinceLast < BETWEEN_RETURNS ? NEVER : 0;
            case DELETED:
                lookedAgain = false;
                return Math.max(AFTER_DELETION, pause);
            default:
                return pause;
        }
    }

    /** Call after a pass. @return the wait before the next one that nobody has to ask for */
    long finished(Reason reason, AetherSync.Pass pass, long now) {
        finishedAt = now;
        if (pass.error != null) {
            networkFailed = pass.error.kind == AetherError.Kind.NETWORK;
            if (pass.error.retryAfterSeconds > 0) {
                long wait = pass.error.retryAfterSeconds * 1000L;
                forbiddenUntil = now + wait;
                return wait;
            }
            long pause = PAUSES[Math.min(failures++, PAUSES.length - 1)];
            pausedUntil = now + pause;
            return pause;
        }
        failures = 0;
        networkFailed = false;
        pausedUntil = LONG_AGO;
        if (pass.more) {
            return GOING_ON;
        }
        if (reason == Reason.DELETED && pass.peers.isEmpty() && !lookedAgain) {
            lookedAgain = true;
            return SECOND_LOOK;
        }
        return REGULAR;
    }
}
