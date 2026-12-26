package app.exteraless.aether;

import org.telegram.messenger.FileLog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Brings the deleted messages of a loaded part of a chat: first from the phone, then from the server. */
final class AetherChatWindow {

    /** How many messages a chat that has nothing else shows. An answer of the server has at most as many. */
    private static final int LATEST = 200;
    /** Each has up to 200 messages. More in one place means a mass deletion, which can wait for the next time. */
    private static final int MAX_CUT_ANSWERS = 10;
    /** As many as the server allows at once. Finding the latest messages takes far fewer. */
    private static final int MAX_SEARCH_REQUESTS = 60;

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

    /** The cache couldn't be read, as on a full disk. */
    private static final class UnreadableException extends RuntimeException {
        UnreadableException(RuntimeException cause) {
            super(cause);
        }
    }

    private static final class Answer {
        /** Null when it went well. */
        final AetherError error;
        final int coveredTo;
        /** The range counts as not asked again. */
        final boolean outdated;

        Answer(AetherError error, int coveredTo, boolean outdated) {
            this.error = error;
            this.coveredTo = coveredTo;
            this.outdated = outdated;
        }
    }

    /**
     * Blocking. Shows what is cached, then asks for the rest and shows that. An empty chat has no
     * place to put messages into, so its latest ones are shown at once, after they were asked for.
     *
     * @param source null to show the cache only
     * @return what stopped it, null when nothing did. After too many cut answers in a row the rest
     * stays not covered and is asked for the next time
     */
    AetherError load(long userId, long peer, AetherRanges.Range range, boolean emptyChat, Source source, Sink sink) {
        try {
            return emptyChat ? loadLatest(userId, peer, range, source, sink) : loadRange(userId, peer, range, source, sink);
        } catch (UnreadableException e) {
            // Only the type: the text may name the row
            FileLog.e("aether: deleted messages weren't read: " + e.getCause().getClass().getSimpleName());
            return AetherError.broken();
        }
    }

    private AetherError loadRange(long userId, long peer, AetherRanges.Range range, Source source, Sink sink) {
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
        show.accept(read(() -> cache.messages(userId, peer, range.min, range.max)));
        if (source == null) {
            return null;
        }
        for (AetherRanges.Range hole : AetherRanges.holes(covered(userId, peer), range.min, range.max)) {
            int min = hole.min;
            int cut = 0;
            while (true) {
                Answer answer = ask(userId, peer, new AetherRanges.Range(min, hole.max), source, show);
                if (answer.error != null) {
                    return answer.error;
                }
                if (answer.coveredTo == hole.max) {
                    break;
                }
                if (++cut == MAX_CUT_ANSWERS) {
                    return null;
                }
                min = answer.coveredTo + 1;
            }
        }
        return null;
    }

    private AetherError loadLatest(long userId, long peer, AetherRanges.Range range, Source source, Sink sink) {
        AetherError error = source != null ? askForLatest(userId, peer, range, source) : null;
        show(peer, latest(userId, peer), sink);
        return error;
    }

    /**
     * The server answers from the oldest message on, and a long chat would take hundreds of requests
     * to get to the latest ones that way. So a cut answer makes this jump ahead, further each time,
     * and a complete one makes it come back by halves.
     */
    private AetherError askForLatest(long userId, long peer, AetherRanges.Range range, Source source) {
        int cutAt = -1;
        long step = 0;
        for (int i = 0; i < MAX_SEARCH_REQUESTS; i++) {
            List<AetherRanges.Range> holes = AetherRanges.holes(covered(userId, peer), range.min, range.max);
            if (holes.isEmpty()) {
                return null;
            }
            AetherRanges.Range hole = holes.get(0);
            List<AetherMessage> latest = latest(userId, peer);
            if (latest.size() == LATEST && latest.get(0).messageId > hole.max) {
                return null;
            }
            int from = hole.min;
            // Anything narrower fits into one answer
            if (hole.min == cutAt + 1 && hole.max - hole.min >= LATEST) {
                boolean topIsUnknown = hole.max == range.max;
                from = (int) Math.min(hole.max, hole.min + (topIsUnknown ? step : (hole.max - hole.min) / 2));
            }
            Answer answer = ask(userId, peer, new AetherRanges.Range(from, hole.max), source, messages -> {
            });
            if (answer.error != null || answer.outdated) {
                return answer.error;
            }
            if (answer.coveredTo < hole.max) {
                cutAt = answer.coveredTo;
                step = Math.min(AetherRanges.OPEN, Math.max(step * 2, answer.coveredTo - from + 1L));
            }
        }
        return null;
    }

    /** One request, saved and then shown. */
    private Answer ask(long userId, long peer, AetherRanges.Range range, Source source, Consumer<List<AetherMessage>> show) {
        // Read before asking: a gap found meanwhile makes this answer too old to cover anything
        int epoch = epoch(userId);
        AetherApi.Result<AetherApi.Window> result = source.ask(peer, range.min, range.max);
        if (!result.isSuccessful()) {
            return new Answer(result.error, 0, false);
        }
        AetherApi.Window window = result.value;
        if (window.coveredMaxId < range.min) {
            return new Answer(AetherError.broken(), 0, false);
        }
        int coveredTo = Math.min(window.coveredMaxId, range.max);
        boolean saved = save(userId, peer, new AetherRanges.Range(range.min, coveredTo), window.messages, epoch);
        show.accept(window.messages);
        return new Answer(saved ? null : AetherError.broken(), coveredTo, saved && epoch(userId) != epoch);
    }

    private List<AetherRanges.Range> covered(long userId, long peer) {
        return read(() -> cache.covered(userId, peer));
    }

    private int epoch(long userId) {
        return read(() -> cache.epoch(userId));
    }

    private static <T> T read(Supplier<T> cached) {
        try {
            return cached.get();
        } catch (RuntimeException e) {
            throw new UnreadableException(e);
        }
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
        List<AetherMessage> page = read(() -> cache.latest(userId, peer, LATEST));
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
            int oldest = page.get(page.size() - 1).messageId;
            page = read(() -> cache.older(userId, peer, oldest, LATEST));
        }
        Collections.reverse(latest);
        return latest;
    }

    private boolean isRemoved(long userId, long peer, AetherMessage message) {
        return removed.isRemoved(userId, peer, message.messageId, (int) message.date);
    }

    /** In parts: the screen adds each at once, and a mass deletion would freeze it. */
    private static void show(long peer, List<AetherMessage> messages, Sink sink) {
        for (int from = 0; from < messages.size(); from += LATEST) {
            sink.show(peer, new ArrayList<>(messages.subList(from, Math.min(from + LATEST, messages.size()))));
        }
    }
}
