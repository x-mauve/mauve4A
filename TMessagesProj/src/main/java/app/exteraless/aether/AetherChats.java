package app.exteraless.aether;

import android.text.TextUtils;

import androidx.collection.LongSparseArray;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/** Deleted messages from Aether in Telegram's chats. Telegram's code talks to no other class about them. */
public final class AetherChats {

    /** How many deleted messages back a quote is looked up. */
    private static final int MAX_QUOTE_DISTANCE = 300;

    private static final AetherChatQueue queue = new AetherChatQueue(Aether::execute, Aether::executeInBackground);
    /** How many screens show a chat. Also read from the storage thread. */
    private static final Map<String, Integer> open = new ConcurrentHashMap<>();

    private static final AetherClearings clearings = new AetherClearings(AetherRemoved::get);

    private AetherChats() {
    }

    /** Aether archives chats with people and bots, and nothing else. */
    public static boolean isSupported(long dialogId, long selfId) {
        return selfId != 0 && DialogObject.isUserDialog(dialogId) && dialogId != selfId && !UserObject.isService(dialogId)
                && !UserObject.isReplyUser(dialogId) && dialogId != UserObject.VERIFY;
    }

    /** Whether Aether archives the chat right now, so what gets deleted in it isn't lost. */
    public static boolean isLive(int account, long dialogId) {
        long userId = userId(account);
        return isSupported(dialogId, userId) && Aether.isConfigured() && AetherAccounts.get().isActive(userId);
    }

    /**
     * Call on the UI thread after a portion of history is on the screen. What belongs to it comes
     * with {@link NotificationCenter#aetherMessagesDidLoad}, maybe in several parts.
     *
     * @param batchMin  with batchMax: the portion, zeros for an empty one
     * @param screenMin with screenMax: the live messages that were there before the portion
     * @param emptyChat nothing live is left in the chat
     * @param shownIds  deleted messages that are on the screen already
     */
    public static void onHistoryLoaded(int account, long dialogId, int batchMin, int batchMax, int screenMin, int screenMax,
                                       boolean reachedStart, boolean reachedEnd, boolean emptyChat, Set<Integer> shownIds) {
        long userId = userId(account);
        if (!isSupported(dialogId, userId) || !Aether.isConfigured()) {
            return;
        }
        AetherRanges.Range range = AetherRanges.portion(batchMin, batchMax, screenMin, screenMax, reachedStart, reachedEnd);
        if (range == null) {
            return;
        }
        queue.add(userId, dialogId, () -> {
            AetherChatSource source = AetherChatSource.of(AetherAccounts.get(), Aether.api(), userId);
            if (source != null || RoomAetherCache.exists()) {
                new AetherChatWindow(RoomAetherCache.get(), AetherRemoved.get()).load(userId, dialogId, range, emptyChat, source,
                        (peer, messages) -> show(account, userId, peer, messages, shownIds, false));
                if (emptyChat) {
                    AetherEmptiedDialogs.refresh(account, Collections.singleton(dialogId));
                }
            }
        });
    }

    /** Runs work on the cache of an account, one after another. Logging out waits for it and forgets what hasn't begun. */
    static void enqueue(long userId, Runnable task) {
        queue.addForAccount(userId, task);
    }

    /** Gives messages that have just come from the feed to the chat on the screen. */
    static void showNew(int account, long dialogId, List<AetherMessage> messages) {
        long userId = userId(account);
        queue.add(userId, dialogId, () -> show(account, userId, dialogId, messages, Collections.emptySet(), true));
    }

    /** Whether a message that has just been deleted stays on the screen, marked as deleted. */
    public static boolean keepsInPlace(int account, MessageObject message) {
        return message != null && !message.scheduled && !message.isSponsored() && !message.isEphemeral()
                && holds(account, message.getDialogId(), message.messageOwner);
    }

    /** Takes messages out of sight on this phone. Call before Telegram deletes them. */
    public static void remove(int account, long dialogId, Collection<Integer> ids) {
        AetherRemoved.get().remove(userId(account), dialogId, ids);
    }

    /** The same for messages that are deleted already: they leave the screen at once. */
    public static void removeDeleted(int account, long dialogId, ArrayList<Integer> ids) {
        remove(account, dialogId, ids);
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.messagesDeleted, ids, 0L, false);
        AetherEmptiedDialogs.refresh(account, Collections.singleton(dialogId));
    }

    public static boolean isRemoved(int account, MessageObject message) {
        return AetherRemoved.get().isRemoved(userId(account), message.getDialogId(), message.getId(), message.messageOwner.date);
    }

    /** Call after the list of removed messages has changed for these chats. An open one shows it at once. */
    static void onRemovedChanged(int account, Collection<Long> peers) {
        for (long peer : peers) {
            if (isOpen(account, peer)) {
                NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.aetherRemovedDidChange, peer);
            }
        }
        if (!peers.isEmpty()) {
            AetherEmptiedDialogs.refresh(account, peers);
        }
    }

    /** Whether to remove what a chat has as soon as it is really cleared: the person can undo that for a few seconds. */
    public static void removeWhenCleared(int account, long dialogId, boolean removing) {
        clearings.plan(userId(account), dialogId, removing);
    }

    /** Call when the person has undone a clearing. */
    public static void onClearingUndone(int account, long dialogId) {
        clearings.forget(userId(account), dialogId);
    }

    /** Call when a whole chat is being cleared, before its messages go. */
    public static void onClearing(int account, long dialogId) {
        clearings.apply(userId(account), dialogId, ConnectionsManager.getInstance(account).getCurrentTime());
    }

    /** @param from with to: the dates that Telegram has cleared, without both ends */
    public static void removeDays(int account, long dialogId, int from, int to) {
        clearings.removeDays(userId(account), dialogId, from, to, ConnectionsManager.getInstance(account).getCurrentTime());
    }

    /** Call when a chat is opened, and once again when it is closed. */
    public static void setOpen(int account, long dialogId, boolean isOpen) {
        open.merge(account + ":" + dialogId, isOpen ? 1 : -1, (count, change) -> count + change > 0 ? count + change : null);
    }

    static boolean isOpen(int account, long dialogId) {
        return open.containsKey(account + ":" + dialogId);
    }

    /** Call when deleted messages look different from now on. */
    public static void redrawOpen() {
        for (String chat : open.keySet()) {
            int separator = chat.indexOf(':');
            NotificationCenter.getInstance(Integer.parseInt(chat.substring(0, separator)))
                    .postNotificationName(NotificationCenter.updateAllMessages, Long.parseLong(chat.substring(separator + 1)));
        }
    }

    /** Whether the file of a deleted message is still needed, because the message stays on the screen. Any thread. */
    public static boolean keepsFiles(int account, long dialogId, TLRPC.Message message) {
        return isOpen(account, dialogId) && holds(account, dialogId, message);
    }

    /** Whether the chat shows this deleted message, or would after loading its place. Reads the disk. */
    public static boolean isKnownDeleted(int account, long dialogId, int messageId) {
        long userId = userId(account);
        if (!isSupported(dialogId, userId) || !RoomAetherCache.exists()) {
            return false;
        }
        return cached(userId, dialogId, messageId) != null;
    }

    /**
     * The deleted message that a quote was made from, 0 for none. Reads the disk.
     *
     * @param beforeId the message with the quote
     * @param authorId 0 when unknown
     */
    public static int findQuoted(int account, long dialogId, int beforeId, long authorId, String quote) {
        long userId = userId(account);
        if (quote.isEmpty() || !isSupported(dialogId, userId) || !RoomAetherCache.exists()) {
            return 0;
        }
        try {
            List<AetherMessage> candidates = RoomAetherCache.get().older(userId, dialogId, beforeId, MAX_QUOTE_DISTANCE);
            candidates.removeIf(message -> isRemoved(userId, dialogId, message));
            return originalOf(candidates, authorId, quote, AetherMessageMapper::label);
        } catch (RuntimeException e) {
            logFailure("deleted messages weren't searched", e);
            return 0;
        }
    }

    /** By the text that the chat shows, so the line of an attachment counts too. */
    static int originalOf(List<AetherMessage> newestFirst, long authorId, String quote, Function<String, String> label) {
        if (quote.isEmpty()) {
            return 0;
        }
        for (AetherMessage message : newestFirst) {
            if ((authorId == 0 || message.from == authorId) && AetherMessageMapper.map(message, label).message.contains(quote)) {
                return message.messageId;
            }
        }
        return 0;
    }

    /**
     * The message whose edit history the menu offers, null for none. Reads the disk for a deleted one.
     *
     * @param album what the message stands together with, null for nothing. Its text may belong to another message
     */
    public static MessageObject withHistory(int account, MessageObject message, List<MessageObject> album) {
        if (message == null || !isLive(account, message.getDialogId())) {
            return null;
        }
        if (hasHistory(account, message)) {
            return message;
        }
        if (album != null) {
            for (MessageObject other : album) {
                if (hasHistory(account, other)) {
                    return other;
                }
            }
        }
        return null;
    }

    private static boolean hasHistory(int account, MessageObject message) {
        TLRPC.Message owner = message.messageOwner;
        if (message.scheduled || message.isSponsored() || message.isEphemeral() || owner.id <= 0 || owner.action != null) {
            return false;
        }
        boolean deleted = message.isAyuDeleted();
        AetherMessage known = deleted && RoomAetherCache.exists() ? cached(userId(account), message.getDialogId(), owner.id) : null;
        return AetherHistory.isOffered(true, deleted, deleted && hasHistory(known, owner.edit_date, owner.edit_hide),
                owner.edit_date, owner.edit_hide);
    }

    /** @param known the server's copy of a deleted message. A message held on the screen may have none yet */
    static boolean hasHistory(AetherMessage known, int editDate, boolean editHidden) {
        return known != null ? known.hasHistory : editDate != 0 && !editHidden;
    }

    /** What a chat without live messages shows. Reads the disk. */
    static AetherLeftovers leftovers(long userId, long dialogId) {
        if (!RoomAetherCache.exists()) {
            return AetherLeftovers.UNKNOWN;
        }
        try {
            return AetherLeftovers.of(RoomAetherCache.get(), AetherRemoved.get(), userId, dialogId);
        } catch (RuntimeException e) {
            logFailure("the newest deleted message wasn't read", e);
            return AetherLeftovers.UNKNOWN;
        }
    }

    static void onLogout(long userId) {
        AetherEmptiedDialogs.onLogout(userId);
        queue.close(userId, () -> {
            if (!RoomAetherCache.exists()) {
                return;
            }
            try {
                RoomAetherCache.get().deleteAccount(userId);
            } catch (RuntimeException e) {
                logFailure("deleted messages weren't erased", e);
            }
        });
        AetherRemoved.get().onLogout(userId);
    }

    private static boolean holds(int account, long dialogId, TLRPC.Message message) {
        return canHold(message) && isLive(account, dialogId)
                && !AetherRemoved.get().isRemoved(userId(account), dialogId, message.id, message.date);
    }

    /** Media that destroys itself has to go for good, and a service message has nothing to keep. */
    static boolean canHold(TLRPC.Message message) {
        return message != null && !(message instanceof TLRPC.TL_messageEmpty) && message.id > 0 && message.action == null
                && message.ttl <= 0 && (message.media == null || message.media.ttl_seconds == 0);
    }

    /** Null also for a message that the person removed. */
    private static AetherMessage cached(long userId, long dialogId, int messageId) {
        try {
            AetherMessage message = RoomAetherCache.get().message(userId, dialogId, messageId);
            return message != null && !message.isEmpty() && !isRemoved(userId, dialogId, message) ? message : null;
        } catch (RuntimeException e) {
            logFailure("a deleted message wasn't read", e);
            return null;
        }
    }

    private static boolean isRemoved(long userId, long dialogId, AetherMessage message) {
        return AetherRemoved.get().isRemoved(userId, dialogId, message.messageId, (int) message.date);
    }

    // Only the type: the text may name the row
    private static void logFailure(String what, RuntimeException e) {
        FileLog.e("aether: " + what + ": " + e.getClass().getSimpleName());
    }

    /** @param fromFeed nobody has asked for them, the chat may not even have a place for them */
    private static void show(int account, long userId, long dialogId, List<AetherMessage> messages, Set<Integer> shownIds, boolean fromFeed) {
        List<AetherMessage> fresh = new ArrayList<>(messages.size());
        // Newest first, as the chat keeps them
        for (int i = messages.size() - 1; i >= 0; i--) {
            AetherMessage message = messages.get(i);
            if (!message.isEmpty() && !shownIds.contains(message.messageId)) {
                fresh.add(message);
            }
        }
        if (fresh.isEmpty()) {
            return;
        }
        List<AetherMessage> quoted = quoted(userId, dialogId, fresh);
        MessagesStorage storage = MessagesStorage.getInstance(account);
        storage.getStorageQueue().postRunnable(() -> {
            Peers peers = new Peers();
            List<TLRPC.TL_message> freshOwners = map(fresh, peers);
            List<TLRPC.TL_message> quotedOwners = map(quoted, peers);
            peers.load(account, storage);
            ArrayList<MessageObject> objects = create(account, freshOwners, peers);
            linkReplies(objects, create(account, quotedOwners, peers));
            AndroidUtilities.runOnUIThread(() -> {
                // The slot may have got another account, and the person may have removed something
                if (userId(account) != userId) {
                    return;
                }
                objects.removeIf(object -> AetherRemoved.get().isRemoved(userId, dialogId, object.getId(), object.messageOwner.date));
                if (objects.isEmpty()) {
                    return;
                }
                MessagesController.getInstance(account).putUsers(peers.users, true);
                MessagesController.getInstance(account).putChats(peers.chats, true);
                NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.aetherMessagesDidLoad, dialogId, objects, fromFeed);
            });
        });
    }

    /** Deleted messages from elsewhere in the chat that the given ones reply to. */
    private static List<AetherMessage> quoted(long userId, long dialogId, List<AetherMessage> messages) {
        Set<Integer> known = new HashSet<>();
        for (AetherMessage message : messages) {
            known.add(message.messageId);
        }
        List<AetherMessage> quoted = new ArrayList<>();
        for (AetherMessage message : messages) {
            if (message.replyToMessageId != 0 && known.add(message.replyToMessageId)) {
                AetherMessage original = cached(userId, dialogId, message.replyToMessageId);
                if (original != null) {
                    quoted.add(original);
                }
            }
        }
        return quoted;
    }

    private static List<TLRPC.TL_message> map(List<AetherMessage> messages, Peers peers) {
        List<TLRPC.TL_message> mapped = new ArrayList<>(messages.size());
        for (AetherMessage message : messages) {
            TLRPC.TL_message owner = AetherMessageMapper.map(message, AetherMessageMapper::label);
            MessagesStorage.addUsersAndChatsFromMessage(owner, peers.userIds, peers.chatIds, null);
            mapped.add(owner);
        }
        return mapped;
    }

    private static ArrayList<MessageObject> create(int account, List<TLRPC.TL_message> owners, Peers peers) {
        ArrayList<MessageObject> objects = new ArrayList<>(owners.size());
        for (TLRPC.TL_message owner : owners) {
            MessageObject object = new MessageObject(account, owner, peers.usersById, peers.chatsById, false, true);
            object.setIsRead();
            object.setContentIsRead();
            objects.add(object);
        }
        return objects;
    }

    private static void linkReplies(List<MessageObject> objects, List<MessageObject> quoted) {
        Map<Integer, MessageObject> byId = new HashMap<>();
        for (MessageObject object : objects) {
            byId.put(object.getId(), object);
        }
        for (MessageObject object : quoted) {
            byId.put(object.getId(), object);
        }
        for (MessageObject object : objects) {
            MessageObject original = object.getReplyMsgId() != 0 ? byId.get(object.getReplyMsgId()) : null;
            if (original != null) {
                object.messageOwner.replyMessage = original.messageOwner;
                object.replyMessageObject = original;
            }
        }
    }

    private static long userId(int account) {
        return UserConfig.getInstance(account).getClientUserId();
    }

    /** Whom the messages name. */
    private static final class Peers {
        final ArrayList<Long> userIds = new ArrayList<>();
        final ArrayList<Long> chatIds = new ArrayList<>();
        final ArrayList<TLRPC.User> users = new ArrayList<>();
        final ArrayList<TLRPC.Chat> chats = new ArrayList<>();
        final LongSparseArray<TLRPC.User> usersById = new LongSparseArray<>();
        final LongSparseArray<TLRPC.Chat> chatsById = new LongSparseArray<>();

        /** On the storage thread. */
        void load(int account, MessagesStorage storage) {
            MessagesController controller = MessagesController.getInstance(account);
            ArrayList<Long> missingUsers = new ArrayList<>();
            for (long id : userIds) {
                TLRPC.User user = controller.getUser(id);
                if (user != null) {
                    usersById.put(id, user);
                } else {
                    missingUsers.add(id);
                }
            }
            ArrayList<Long> missingChats = new ArrayList<>();
            for (long id : chatIds) {
                TLRPC.Chat chat = controller.getChat(id);
                if (chat != null) {
                    chatsById.put(id, chat);
                } else {
                    missingChats.add(id);
                }
            }
            try {
                if (!missingUsers.isEmpty()) {
                    storage.getUsersInternal(missingUsers, users);
                }
                if (!missingChats.isEmpty()) {
                    storage.getChatsInternal(TextUtils.join(",", missingChats), chats);
                }
            } catch (Exception e) {
                // Without a name the chat shows the one that came with the forward
                FileLog.e(e);
            }
            for (TLRPC.User user : users) {
                usersById.put(user.id, user);
            }
            for (TLRPC.Chat chat : chats) {
                chatsById.put(chat.id, chat);
            }
        }
    }
}
