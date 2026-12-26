package app.exteraless.aether;

import java.util.HashMap;
import java.util.Map;

/**
 * Decides when an account that the server has shut out asks whether that is over: nothing else would tell
 * this phone. Times are milliseconds of a clock that never goes back.
 */
final class AetherRecheck {

    private static final long REGULAR = 15 * 60_000;
    /** Whoever opens the app or gets the network back may have just put things right. */
    private static final long BETWEEN_RETURNS = 60_000;

    private final Map<Long, Long> askedAt = new HashMap<>();

    /** Counts as asked when it says yes. Any thread. */
    synchronized boolean isDue(long userId, AetherSyncSchedule.Reason reason, long now) {
        Long last = askedAt.get(userId);
        if (last != null && now - last < (reason == AetherSyncSchedule.Reason.DELETED ? REGULAR : BETWEEN_RETURNS)) {
            return false;
        }
        askedAt.put(userId, now);
        return true;
    }
}
