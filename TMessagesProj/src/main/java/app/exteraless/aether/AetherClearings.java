package app.exteraless.aether;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Chats that the person chose to remove from mauve while clearing them. The clearing can be undone for a few
 * seconds, so nothing is removed until it really happens.
 */
final class AetherClearings {

    private final Supplier<AetherRemoved> removed;
    private final Set<String> planned = new HashSet<>();

    AetherClearings(Supplier<AetherRemoved> removed) {
        this.removed = removed;
    }

    private static String key(long userId, long peer) {
        return userId + ":" + peer;
    }

    /** Call for every confirmed dialog, with the choice made in it: the last one decides. */
    synchronized void plan(long userId, long peer, boolean removing) {
        if (removing) {
            planned.add(key(userId, peer));
        } else {
            planned.remove(key(userId, peer));
        }
    }

    synchronized void forget(long userId, long peer) {
        planned.remove(key(userId, peer));
    }

    /** The whole chat is being cleared. */
    synchronized void apply(long userId, long peer, int now) {
        if (planned.remove(key(userId, peer))) {
            removed.get().removeDates(userId, peer, 0, now);
        }
    }

    /** @param from with to: what Telegram has cleared, without both ends */
    void removeDays(long userId, long peer, int from, int to, int now) {
        // Today isn't over: what is deleted later stays in the chat
        removed.get().removeDates(userId, peer, from + 1, Math.min(now, to - 1));
    }
}
