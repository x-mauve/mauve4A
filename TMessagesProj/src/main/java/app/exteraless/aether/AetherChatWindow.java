package app.exteraless.aether;

import org.telegram.messenger.FileLog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Brings the deleted messages of a loaded part of a chat: first from the phone, then from the server. */
final class AetherChatWindow {

    /** How many messages a chat that has nothing else shows. */
    private static final int LATEST = 200;
    /** Each has up to 200 messages. More in one place means a mass deletion, which can wait for the next time. */
    private static final int MAX_CUT_ANSWERS = 10;

    interface Source {
        AetherApi.Result<AetherApi.Window> ask(long peer, int minId, int maxId);
    }

    interface Sink {
        void show(long peer, List<AetherMessage> messages);
    }

    private final AetherCache cache;
    private final AetherRemoved removed;

    AetherChatWindow(AetherCache cache, AetherRemoved removed) {
        this.cache = cache;
        this.removed = removed;
    }

    /**
     * Blocking. Shows what is cached, then asks for the rest and shows that. An empty chat has no
     * place to put messages into, so its latest ones are shown at once, after everything was asked.
     *
     * @param source null to show the cache only
     * @return what stopped it, null when nothing did. After too many cut answers in a row the rest
     * stays not covered and is asked for the next time
     */
    AetherError load(long userId, long peer, AetherRanges.Range range, boolean emptyChat, Source source, Sink sink) {
        if (emptyChat) {
            AetherError error = source != null ? ask(userId, peer, range, source, messages -> {
            }) : null;
            show(peer, latest(userId, peer), sink);
            return error;
        }
        Set<Integer> shown = new HashSet<>();
        Consumer<List<AetherMessage>> show = messages -> {
            List<AetherMessage> fresh = new ArrayList<>(messages.size());
            for (AetherMessage message : messages) {
                if (!isRemoved(userId, peer, message) && shown.add(message.messageId)) {
                    fresh.add(message);
                }
            }
            show(peer, fresh, sink);
        };
        show.accept(cache.messages(userId, peer, range.min, range.max));
        return source != null ? ask(userId, peer, range, source, show) : null;
    }

    private AetherError ask(long userId, long peer, AetherRanges.Range range, Source source,
                            Consumer<List<AetherMessage>> show) {
        for (AetherRanges.Range hole : AetherRanges.holes(cache.covered(userId, peer), range.min, range.max)) {
            int min = hole.min;
            int cut = 0;
            while (true) {
                // Read before asking: a gap found meanwhile makes this answer too old to cover anything
                int epoch = cache.epoch(userId);
                AetherApi.Result<AetherApi.Window> result = source.ask(peer, min, hole.max);
                if (!result.isSuccessful()) {
                    return result.error;
                }
                AetherApi.Window window = result.value;
                if (window.coveredMaxId < min) {
                    return AetherError.broken();
                }
                AetherRanges.Range answered = new AetherRanges.Range(min, Math.min(window.coveredMaxId, hole.max));
                boolean saved = save(userId, peer, answered, window.messages, epoch);
                show.accept(window.messages);
                if (!saved) {
                    return AetherError.broken();
                }
                if (answered.max == hole.max) {
                    break;
                }
                if (++cut == MAX_CUT_ANSWERS) {
                    return null;
                }
                min = answered.max + 1;
            }
        }
        return null;
    }

    private boolean save(long userId, long peer, AetherRanges.Range answered, List<AetherMessage> messages, int epoch) {
        try {
            cache.saveWindow(userId, peer, answered, messages, epoch);
            return true;
        } catch (RuntimeException e) {
            // A full disk. Only the type: the text may name the row
            FileLog.e("aether: deleted messages weren't saved: " + e.getClass().getSimpleName());
            return false;
        }
    }

    /** Ascending, without the removed ones and not fewer because of them. */
    private List<AetherMessage> latest(long userId, long peer) {
        List<AetherMessage> latest = new ArrayList<>();
        List<AetherMessage> page = cache.latest(userId, peer, LATEST);
        Collections.reverse(page);
        while (!page.isEmpty()) {
            for (AetherMessage message : page) {
                if (latest.size() < LATEST && !isRemoved(userId, peer, message)) {
                    latest.add(message);
                }
            }
            if (latest.size() == LATEST || page.size() < LATEST) {
                break;
            }
            page = cache.older(userId, peer, page.get(page.size() - 1).messageId, LATEST);
        }
        Collections.reverse(latest);
        return latest;
    }

    private boolean isRemoved(long userId, long peer, AetherMessage message) {
        return removed.isRemoved(userId, peer, message.messageId, (int) message.date);
    }

    private static void show(long peer, List<AetherMessage> messages, Sink sink) {
        if (!messages.isEmpty()) {
            sink.show(peer, messages);
        }
    }
}
