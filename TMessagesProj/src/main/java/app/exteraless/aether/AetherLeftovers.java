package app.exteraless.aether;

import java.util.List;

/** What the phone knows of a chat that has no live messages left. */
final class AetherLeftovers {

    /** Where a chat belongs that the other side has emptied. */
    enum Place {
        /** In the chat list. It has something to show or may still get it. */
        LISTED,
        /** Not in the list for now: the person removed everything it had, and may restore it. */
        HIDDEN,
        /** Not in the list: nothing is known of it, and nothing will come. */
        NONE
    }

    private static final int PAGE = 50;
    static final AetherLeftovers UNKNOWN = new AetherLeftovers(null, false);

    /** The last message that can be shown, null for none. */
    final AetherMessage newest;
    /** There were messages to show, and the person removed every one of them. */
    final boolean allRemoved;

    private AetherLeftovers(AetherMessage newest, boolean allRemoved) {
        this.newest = newest;
        this.allRemoved = allRemoved;
    }

    /** @param live whether Aether may still bring something */
    Place place(boolean live) {
        if (newest != null) {
            return Place.LISTED;
        }
        return allRemoved ? Place.HIDDEN : live ? Place.LISTED : Place.NONE;
    }

    static AetherLeftovers of(AetherCache cache, AetherRemoved removed, long userId, long peer) {
        int beforeId = AetherRanges.OPEN;
        boolean anyRemoved = false;
        while (true) {
            List<AetherMessage> page = cache.older(userId, peer, beforeId, PAGE);
            for (AetherMessage message : page) {
                if (message.isEmpty()) {
                    continue;
                }
                if (!removed.isRemoved(userId, peer, message.messageId, (int) message.date)) {
                    return new AetherLeftovers(message, false);
                }
                anyRemoved = true;
            }
            if (page.size() < PAGE) {
                return new AetherLeftovers(null, anyRemoved);
            }
            beforeId = page.get(page.size() - 1).messageId;
        }
    }
}
