package app.exteraless.aether;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * What the person chose to remove from mauve together with a chat. The clearing can be undone for a few
 * seconds, so nothing is removed until it really happens.
 */
final class AetherClearings {

    private static final class Key {
        final long userId;
        final long peer;

        Key(long userId, long peer) {
            this.userId = userId;
            this.peer = peer;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key && ((Key) other).userId == userId && ((Key) other).peer == peer;
        }

        @Override
        public int hashCode() {
            return Objects.hash(userId, peer);
        }
    }

    private final Supplier<AetherRemoved> removed;
    /** The dates to remove, without both ends. */
    private final Map<Key, int[]> planned = new HashMap<>();

    AetherClearings(Supplier<AetherRemoved> removed) {
        this.removed = removed;
    }

    /** @param to with from: what Telegram clears, without both ends. Zeros for the whole chat */
    synchronized void plan(long userId, long peer, int from, int to) {
        planned.put(new Key(userId, peer), new int[]{from, to});
    }

    synchronized void forget(long userId, long peer) {
        planned.remove(new Key(userId, peer));
    }

    /** The chat is being cleared. */
    synchronized void apply(long userId, long peer, int now) {
        int[] dates = planned.remove(new Key(userId, peer));
        if (dates != null) {
            // Today isn't over: what is deleted later stays in the chat
            int to = dates[1] == 0 ? now : Math.min(now, dates[1] - 1);
            removed.get().removeDates(userId, peer, dates[1] == 0 ? 0 : dates[0] + 1, to);
        }
    }
}
