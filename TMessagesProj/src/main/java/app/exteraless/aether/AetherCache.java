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

    /** Where the feed of an account stands. */
    final class SyncState {
        /** Whose feed it is, null for nobody's. */
        final String deviceId;
        /** Null to start over. */
        final String cursor;
        final int epoch;
        /** Unix seconds, 0 for never. */
        final long lastSuccessAt;
        /** Whether the feed of this device has been read to its end once. */
        final boolean firstPassDone;

        SyncState(String deviceId, String cursor, int epoch, long lastSuccessAt, boolean firstPassDone) {
            this.deviceId = deviceId;
            this.cursor = cursor;
            this.epoch = epoch;
            this.lastSuccessAt = lastSuccessAt;
            this.firstPassDone = firstPassDone;
        }
    }

    /** Never null. */
    SyncState syncState(long userId);

    /** Messages of any chats and the place in the feed after them, in one transaction. */
    void saveFeed(long userId, List<AetherMessage> messages, SyncState next);

    /** Forgets the messages, the covered ranges and the place in the feed. The epoch stays, requests may still run in it. */
    void clear(long userId);

    /** How many messages of the account are on this phone. */
    int count(long userId);

    void deleteAccount(long userId);

    interface KeyVisitor {
        void visit(long peer, int messageId, int date);
    }

    /** Every message of the account that has something to show, in no order. */
    void forEachKey(long userId, KeyVisitor visitor);
}
