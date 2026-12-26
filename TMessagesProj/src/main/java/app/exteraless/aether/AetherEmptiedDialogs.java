package app.exteraless.aether;

import com.radolyn.ayugram.database.AyuData;
import com.radolyn.ayugram.database.entities.DeletedDialog;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Chats that were emptied by the other side. Telegram drops them, mauve keeps them in the list with the
 * last deleted message. UI thread in and out.
 */
public final class AetherEmptiedDialogs {

    /** Accounts whose chats are back since the start of the app. */
    private static final Set<Long> restored = new HashSet<>();
    /** Chats with nothing to wait for: their last message was removed from mauve or can't be kept. */
    private static final Set<String> finished = new HashSet<>();

    private AetherEmptiedDialogs() {
    }

    /** Call when the last messages of a chat are deleted and it has no others, before the chat list drops them. */
    public static void onLastDeleted(int account, long dialogId, List<MessageObject> last) {
        finished.remove(key(account, dialogId));
        if (!AetherChats.isLive(account, dialogId)) {
            return;
        }
        for (MessageObject message : last) {
            if (AetherChats.keepsInPlace(account, message)) {
                return;
            }
        }
        finished.add(key(account, dialogId));
    }

    /** @return true when the chat stays in the list */
    public static boolean onEmptied(int account, long dialogId) {
        boolean isFinished = finished.remove(key(account, dialogId));
        if (!AetherChats.isLive(account, dialogId)) {
            return false;
        }
        long userId = userId(account);
        TLRPC.Dialog dialog = MessagesController.getInstance(account).dialogs_dict.get(dialogId);
        AetherLeftovers leftovers = AetherChats.leftovers(userId, dialogId);
        AetherMessage newest = leftovers.newest;
        boolean isOver = newest == null && (dialog == null || isFinished);
        if (isOver && !leftovers.allRemoved) {
            return false;
        }
        DeletedDialog emptied = new DeletedDialog();
        emptied.userId = userId;
        emptied.dialogId = dialogId;
        emptied.folderId = dialog != null ? dialog.folder_id : 0;
        emptied.topMessage = newest != null ? newest.messageId : 0;
        // Until the feed brings what was deleted, the chat stands where it stood
        emptied.lastMessageDate = dialog != null ? dialog.last_message_date : newest != null ? (int) newest.date : 0;
        emptied.entityCreateDate = (int) (System.currentTimeMillis() / 1000);
        write(() -> AyuData.getDeletedDialogDao().insert(emptied));
        if (isOver) {
            // Leaves the list as in Telegram, but restored messages can bring it back
            return false;
        }
        if (apply(account, emptied, newest)) {
            onChanged(account);
        }
        return true;
    }

    public static void forget(int account, long dialogId) {
        long userId = userId(account);
        if (DialogObject.isUserDialog(dialogId)) {
            write(() -> AyuData.getDeletedDialogDao().delete(userId, dialogId));
        }
    }

    /** Call when the list has been read from the storage. */
    public static void restore(int account) {
        long userId = userId(account);
        if (userId != 0 && Aether.isConfigured() && restored.add(userId)) {
            update(account, userId, null);
        }
    }

    /** Call when deleted messages of these chats have come. */
    static void refresh(int account, Collection<Long> peers) {
        update(account, userId(account), peers);
    }

    static void onLogout(long userId) {
        AndroidUtilities.runOnUIThread(() -> restored.remove(userId));
        write(() -> {
            List<Long> dialogIds = new ArrayList<>();
            for (DeletedDialog emptied : AyuData.getDeletedDialogDao().getAll(userId)) {
                dialogIds.add(emptied.dialogId);
            }
            if (!dialogIds.isEmpty()) {
                AyuData.getDeletedDialogDao().deleteAll(userId, dialogIds);
            }
        });
    }

    /** @param peers null for all */
    private static void update(int account, long userId, Collection<Long> peers) {
        write(() -> {
            ArrayList<DeletedDialog> found = new ArrayList<>();
            ArrayList<AetherMessage> messages = new ArrayList<>();
            ArrayList<Long> userIds = new ArrayList<>();
            ArrayList<Long> hidden = new ArrayList<>();
            for (DeletedDialog emptied : AyuData.getDeletedDialogDao().getAll(userId)) {
                if (peers != null && !peers.contains(emptied.dialogId)) {
                    continue;
                }
                AetherLeftovers leftovers = AetherChats.leftovers(userId, emptied.dialogId);
                AetherMessage newest = leftovers.newest;
                switch (leftovers.place(AetherChats.isLive(account, emptied.dialogId))) {
                    case LISTED:
                        found.add(emptied);
                        messages.add(newest);
                        userIds.add(emptied.dialogId);
                        break;
                    case HIDDEN:
                        // Its row stays, or restored messages couldn't bring the chat back
                        if (peers != null) {
                            hidden.add(emptied.dialogId);
                        }
                        break;
                }
            }
            MessagesStorage storage = MessagesStorage.getInstance(account);
            if (!hidden.isEmpty()) {
                storage.getStorageQueue().postRunnable(() -> {
                    hidden.removeIf(dialogId -> {
                        boolean hasMessages = hasMessages(storage, dialogId);
                        if (hasMessages) {
                            write(() -> AyuData.getDeletedDialogDao().delete(userId, dialogId));
                        }
                        return hasMessages;
                    });
                    AndroidUtilities.runOnUIThread(() -> drop(account, userId, hidden));
                });
            }
            if (found.isEmpty()) {
                return;
            }
            storage.getStorageQueue().postRunnable(() -> {
                // Who has got a message since isn't emptied anymore, and an old deleted one isn't its last
                for (int i = found.size() - 1; i >= 0; i--) {
                    long dialogId = found.get(i).dialogId;
                    if (hasMessages(storage, dialogId)) {
                        found.remove(i);
                        messages.remove(i);
                        write(() -> AyuData.getDeletedDialogDao().delete(userId, dialogId));
                    }
                }
                ArrayList<TLRPC.User> users = new ArrayList<>();
                try {
                    storage.getUsersInternal(userIds, users);
                } catch (Exception e) {
                    FileLog.e(e);
                }
                AndroidUtilities.runOnUIThread(() -> {
                    if (userId(account) != userId) {
                        return;
                    }
                    MessagesController controller = MessagesController.getInstance(account);
                    controller.putUsers(users, true);
                    boolean changed = false;
                    for (int i = 0; i < found.size(); i++) {
                        if (controller.getUser(found.get(i).dialogId) != null) {
                            changed |= apply(account, found.get(i), messages.get(i));
                        }
                    }
                    if (changed) {
                        onChanged(account);
                    }
                });
            });
        });
    }

    /** Lets Telegram take away chats that have nothing to show anymore. */
    private static void drop(int account, long userId, List<Long> dialogIds) {
        if (userId(account) != userId) {
            return;
        }
        MessagesController controller = MessagesController.getInstance(account);
        for (long dialogId : dialogIds) {
            if (controller.dialogs_dict.get(dialogId) != null && !hasLiveMessage(controller, dialogId)) {
                finished.add(key(account, dialogId));
                controller.deleteDialog(dialogId, 3);
            }
        }
    }

    private static boolean hasLiveMessage(MessagesController controller, long dialogId) {
        ArrayList<MessageObject> last = controller.dialogMessage.get(dialogId);
        return last != null && !last.isEmpty() && last.get(0) != null && !last.get(0).deleted && !last.get(0).isAyuDeleted();
    }

    private static String key(int account, long dialogId) {
        return account + ":" + dialogId;
    }

    /** On the storage thread. */
    private static boolean hasMessages(MessagesStorage storage, long dialogId) {
        SQLiteCursor cursor = null;
        try {
            cursor = storage.getDatabase().queryFinalized("SELECT mid FROM messages_v2 WHERE uid = ? LIMIT 1", dialogId);
            return cursor.next();
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        } finally {
            if (cursor != null) {
                cursor.dispose();
            }
        }
    }

    /** @param newest null when nothing is known about its messages yet */
    private static boolean apply(int account, DeletedDialog emptied, AetherMessage newest) {
        MessagesController controller = MessagesController.getInstance(account);
        long dialogId = emptied.dialogId;
        TLRPC.Dialog dialog = controller.dialogs_dict.get(dialogId);
        if (dialog != null && hasLiveMessage(controller, dialogId)) {
            // Somebody has written since
            return false;
        }
        if (dialog == null) {
            dialog = new TLRPC.TL_dialog();
            dialog.id = dialogId;
            dialog.peer = new TLRPC.TL_peerUser();
            dialog.peer.user_id = dialogId;
            dialog.folder_id = emptied.folderId;
            dialog.notify_settings = new TLRPC.TL_peerNotifySettings();
            controller.addRestoredDialog(dialog);
        }
        dialog.top_message = newest != null ? newest.messageId : 0;
        dialog.last_message_date = newest != null ? (int) newest.date : emptied.lastMessageDate;
        dialog.unread_count = 0;
        dialog.unread_mark = false;
        if (newest == null) {
            controller.dialogMessage.remove(dialogId);
            return true;
        }
        TLRPC.TL_message owner = AetherMessageMapper.map(newest, AetherMessageMapper::label);
        MessageObject message = new MessageObject(account, owner, false, true);
        message.setIsRead();
        message.setContentIsRead();
        ArrayList<MessageObject> messages = new ArrayList<>();
        messages.add(message);
        controller.dialogMessage.put(dialogId, messages);
        return true;
    }

    private static void onChanged(int account) {
        MessagesController.getInstance(account).sortDialogs(null);
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.dialogsNeedReload);
    }

    private static void write(Runnable task) {
        Utilities.globalQueue.postRunnable(() -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                // A full disk. Only the type: the text may name the row
                FileLog.e("aether: emptied chats weren't saved: " + e.getClass().getSimpleName());
            }
        });
    }

    private static long userId(int account) {
        return UserConfig.getInstance(account).getClientUserId();
    }
}
