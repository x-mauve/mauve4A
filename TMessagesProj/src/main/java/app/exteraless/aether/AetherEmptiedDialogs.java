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

    private AetherEmptiedDialogs() {
    }

    /** @return true when the chat stays in the list */
    public static boolean onEmptied(int account, long dialogId) {
        if (!AetherChats.isLive(account, dialogId)) {
            return false;
        }
        long userId = userId(account);
        TLRPC.Dialog dialog = MessagesController.getInstance(account).dialogs_dict.get(dialogId);
        AetherMessage newest = AetherChats.newest(userId, dialogId);
        if (dialog == null && newest == null) {
            return false;
        }
        DeletedDialog emptied = new DeletedDialog();
        emptied.userId = userId;
        emptied.dialogId = dialogId;
        emptied.folderId = dialog != null ? dialog.folder_id : 0;
        emptied.topMessage = newest != null ? newest.messageId : 0;
        // Until the feed brings what was deleted, the chat stands where it stood
        emptied.lastMessageDate = dialog != null ? dialog.last_message_date : (int) newest.date;
        emptied.entityCreateDate = (int) (System.currentTimeMillis() / 1000);
        write(() -> AyuData.getDeletedDialogDao().insert(emptied));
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
            for (DeletedDialog emptied : AyuData.getDeletedDialogDao().getAll(userId)) {
                if (peers != null && !peers.contains(emptied.dialogId)) {
                    continue;
                }
                AetherMessage newest = AetherChats.newest(userId, emptied.dialogId);
                // A chat with nothing to show is worth a place only as long as something may come
                if (newest != null || AetherChats.isLive(account, emptied.dialogId)) {
                    found.add(emptied);
                    messages.add(newest);
                    userIds.add(emptied.dialogId);
                }
            }
            if (found.isEmpty()) {
                return;
            }
            MessagesStorage storage = MessagesStorage.getInstance(account);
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
        ArrayList<MessageObject> last = controller.dialogMessage.get(dialogId);
        if (dialog != null && last != null && !last.isEmpty() && last.get(0) != null && !last.get(0).deleted && !last.get(0).isAyuDeleted()) {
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
