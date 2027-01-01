package app.exteraless.aether;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_update;

import java.util.ArrayList;
import java.util.Collections;

/** Takes a message to the bot out of the answer, so no chat shows it, and deletes it on both sides. */
public final class AetherSentMessage {

    private AetherSentMessage() {
    }

    public static void hide(int account, TLRPC.Updates updates, long randomId, long botId, boolean chatExists) {
        int messageId = 0;
        if (updates instanceof TLRPC.TL_updateShortSentMessage) {
            messageId = updates.id;
            MessagesController.getInstance(account).processNewDifferenceParams(-1, updates.pts, updates.date, updates.pts_count);
        } else {
            for (TLRPC.Update update : updates.updates) {
                if (update instanceof TL_update.TL_updateMessageID && ((TL_update.TL_updateMessageID) update).random_id == randomId) {
                    messageId = ((TL_update.TL_updateMessageID) update).id;
                }
            }
            for (int i = updates.updates.size() - 1; i >= 0; i--) {
                TLRPC.Update update = updates.updates.get(i);
                if (messageId != 0 && update instanceof TL_update.TL_updateNewMessage && ((TL_update.TL_updateNewMessage) update).message.id == messageId) {
                    TL_update.TL_updateNewMessage newMessage = (TL_update.TL_updateNewMessage) update;
                    updates.updates.remove(i);
                    MessagesController.getInstance(account).processNewDifferenceParams(-1, newMessage.pts, -1, newMessage.pts_count);
                }
            }
            MessagesController.getInstance(account).processUpdates(updates, false);
        }
        if (messageId == 0) {
            // The bot deletes the message too, only later
            FileLog.e("aether: the message to the bot has no ID");
            return;
        }
        int id = messageId;
        AndroidUtilities.runOnUIThread(() -> {
            if (chatExists) {
                deleteMessage(account, botId, id, false);
            } else {
                deleteChat(account, botId, id);
            }
        });
    }

    private static void deleteMessage(int account, long botId, int id, boolean onlyHere) {
        MessagesController.getInstance(account).deleteMessages(new ArrayList<>(Collections.singletonList(id)), null, null, botId, 0, true, 0, onlyHere);
    }

    /** Not deleteDialog: it would also take what the bot may have written meanwhile. */
    private static void deleteChat(int account, long botId, int messageId) {
        TLRPC.TL_messages_deleteHistory req = new TLRPC.TL_messages_deleteHistory();
        req.peer = MessagesController.getInstance(account).getInputPeer(botId);
        req.max_id = messageId;
        req.revoke = true;
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> {
            if (response instanceof TLRPC.TL_messages_affectedHistory) {
                TLRPC.TL_messages_affectedHistory affected = (TLRPC.TL_messages_affectedHistory) response;
                MessagesController.getInstance(account).processNewDifferenceParams(-1, affected.pts, -1, affected.pts_count);
            }
            AndroidUtilities.runOnUIThread(() -> {
                // Telegram may have brought the message another way before it was deleted
                TLRPC.Dialog dialog = MessagesController.getInstance(account).dialogs_dict.get(botId);
                if (dialog != null && dialog.top_message == messageId) {
                    deleteMessage(account, botId, messageId, true);
                    MessagesController.getInstance(account).deleteDialog(botId, 3);
                }
            });
        });
    }
}
