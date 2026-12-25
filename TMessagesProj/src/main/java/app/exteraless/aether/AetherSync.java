package app.exteraless.aether;

import org.telegram.messenger.FileLog;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

import java.util.function.LongSupplier;

/** Reads the feed of deleted messages from where the last pass stopped. Blocks. */
final class AetherSync {

    /** Of up to 100 messages. */
    static final int MAX_PAGES = 20;
    /** How far the clocks of the phone and of the server may be apart without a gap, in seconds. */
    private static final long CLOCK_DIFFERENCE = 300;

    interface Source {
        /** @param cursor null for the first page */
        AetherApi.Result<AetherApi.Feed> page(String cursor);
    }

    static final class Pass {
        /** Chats that got something. */
        final Set<Long> peers;
        private final List<AetherMessage> messages;
        /** Stopped halfway, the next pass goes on from there. */
        final boolean more;
        /** Null when it went well. */
        final AetherError error;

        Pass(Set<Long> peers, boolean more, AetherError error) {
            this(peers, new ArrayList<>(), more, error);
        }

        private Pass(Set<Long> peers, List<AetherMessage> messages, boolean more, AetherError error) {
            this.peers = peers;
            this.messages = messages;
            this.more = more;
            this.error = error;
        }

        /** What the pass has brought to a chat: the messages with the greatest numbers, ascending. */
        List<AetherMessage> latest(long peer, int limit) {
            TreeMap<Integer, AetherMessage> latest = new TreeMap<>();
            for (AetherMessage message : messages) {
                if (message.peer == peer) {
                    latest.put(message.messageId, message);
                    if (latest.size() > limit) {
                        latest.pollFirstEntry();
                    }
                }
            }
            return new ArrayList<>(latest.values());
        }
    }

    private final AetherCache cache;
    private final LongSupplier now;
    private final LongSupplier elapsedMillis;

    /** @param now Unix seconds by the server's clock */
    AetherSync(AetherCache cache, LongSupplier now) {
        this(cache, now, () -> System.nanoTime() / 1_000_000);
    }

    AetherSync(AetherCache cache, LongSupplier now, LongSupplier elapsedMillis) {
        this.cache = cache;
        this.now = now;
        this.elapsedMillis = elapsedMillis;
    }

    /** What came before an error is kept. */
    Pass run(long userId, String deviceId, Source source) {
        Set<Long> peers = new HashSet<>();
        List<AetherMessage> messages = new ArrayList<>();
        try {
            AetherCache.SyncState state = cache.syncState(userId);
            if (!deviceId.equals(state.deviceId)) {
                // The server ties a cursor to its device. The time of the last success still tells whether there is a gap
                state = new AetherCache.SyncState(deviceId, null, state.epoch, state.lastSuccessAt, false);
            }
            String cursor = state.cursor;
            boolean restarted = false;
            for (int page = 0; page < MAX_PAGES; page++) {
                long askedAt = elapsedMillis.getAsLong();
                AetherApi.Result<AetherApi.Feed> answer = source.page(cursor);
                if (!answer.isSuccessful()) {
                    if (answer.error.kind == AetherError.Kind.BAD_REQUEST && cursor != null && !restarted) {
                        // The server can't open it anymore, as after a change of its key
                        cursor = null;
                        restarted = true;

                        continue;
                    }
                    return new Pass(peers, messages, false, answer.error);
                }
                AetherApi.Feed feed = answer.value;
                state = next(state, feed, askedAt);
                cache.saveFeed(userId, feed.deleted, state);
                messages.addAll(feed.deleted);
                for (AetherMessage message : feed.deleted) {
                    peers.add(message.peer);
                }
                if (!feed.hasMore) {
                    return new Pass(peers, messages, false, null);
                }
                cursor = feed.cursor;
            }
            return new Pass(peers, messages, true, null);
        } catch (RuntimeException e) {
            // A full disk. Only the type: the text may name the row
            FileLog.e("aether: the feed wasn't saved: " + e.getClass().getSimpleName());
            return new Pass(peers, messages, false, AetherError.broken());
        }
    }

    private AetherCache.SyncState next(AetherCache.SyncState state, AetherApi.Feed feed, long askedAt) {
        boolean gap = state.lastSuccessAt != 0 && feed.since > state.lastSuccessAt + CLOCK_DIFFERENCE;
        long lastSuccessAt = state.lastSuccessAt;
        if (!feed.hasMore) {
            // When the page was asked for: a deletion that happened since isn't in it. The clock is read only
            // now, because the request may have corrected it
            lastSuccessAt = now.getAsLong() - (elapsedMillis.getAsLong() - askedAt) / 1000;
        }
        return new AetherCache.SyncState(state.deviceId, feed.cursor, gap ? state.epoch + 1 : state.epoch, lastSuccessAt,
                state.firstPassDone || !feed.hasMore);
    }
}
