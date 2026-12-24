package app.exteraless.aether;

import java.util.List;

/** What the phone knows of a chat that has no live messages left. */
final class AetherLeftovers {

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
