package app.exteraless.aether;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongPredicate;

/** Where the removed messages were that this phone can show again. */
public final class AetherRemovedChats {

    public static final class Chat {
        public final long peer;
        public final int count;

        private Chat(long peer, int count) {
            this.peer = peer;
            this.count = count;
        }
    }

    private AetherRemovedChats() {
    }

    /**
     * Chats with removed messages this phone knows, the biggest number first. Goes through the whole
     * cache of the account: not for the UI thread.
     *
     * @param isHidden chats to leave out
     */
    static List<Chat> list(AetherCache cache, AetherRemoved removed, long userId, LongPredicate isHidden) {
        // Null for a hidden chat, so that every chat is asked about once
        Map<Long, Integer> counts = new HashMap<>();
        cache.forEachKey(userId, (peer, messageId, date) -> {
            if (!counts.containsKey(peer)) {
                counts.put(peer, isHidden.test(peer) ? null : 0);
            }
            Integer count = counts.get(peer);
            if (count != null && removed.isRemoved(userId, peer, messageId, date)) {
                counts.put(peer, count + 1);
            }
        });
        List<Chat> chats = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : counts.entrySet()) {
            if (entry.getValue() != null && entry.getValue() > 0) {
                chats.add(new Chat(entry.getKey(), entry.getValue()));
            }
        }
        // Equal ones keep their places when the list is made anew
        chats.sort((a, b) -> a.count != b.count ? Integer.compare(b.count, a.count) : Long.compare(a.peer, b.peer));
        return chats;
    }

    static int total(List<Chat> chats) {
        int total = 0;
        for (Chat chat : chats) {
            total += chat.count;
        }
        return total;
    }
}
