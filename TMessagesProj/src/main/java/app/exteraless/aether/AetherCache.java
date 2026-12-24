package app.exteraless.aether;

import java.util.List;

/** Deleted messages the server gave, and which ranges it was asked for. Blocks. */
interface AetherCache {

    /** Ascending. */
    List<AetherMessage> messages(long userId, long peer, int minId, int maxId);

    /** The newest ones, ascending. */
    List<AetherMessage> latest(long userId, long peer, int limit);

    /** Newest first. */
    List<AetherMessage> older(long userId, long peer, int beforeId, int limit);

    /** Null for none. */
    AetherMessage message(long userId, long peer, int messageId);

    /** Grows when deletions may have been missed: everything asked before counts as not asked then. */
    int epoch(long userId);

    /** Of the current epoch. */
    List<AetherRanges.Range> covered(long userId, long peer);

    /**
     * Messages and the covered range in one transaction.
     *
     * @param epoch the one the request started in. If it is over, the messages are saved and nothing is covered
     */
    void saveWindow(long userId, long peer, AetherRanges.Range answered, List<AetherMessage> messages, int epoch);

    void deleteAccount(long userId);

    interface KeyVisitor {
        void visit(long peer, int messageId, int date);
    }

    /** Every message of the account that has something to show, in no order. */
    void forEachKey(long userId, KeyVisitor visitor);
}
