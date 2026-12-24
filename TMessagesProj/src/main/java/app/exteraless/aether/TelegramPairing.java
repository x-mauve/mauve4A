package app.exteraless.aether;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_account;
import org.telegram.tgnet.tl.TL_update;

import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Tells the bot the code from the person's own account and leaves no trace of it in their chats.
 * One object per attempt. Never call it from the UI thread.
 */
final class TelegramPairing implements AetherPairing.Telegram {

    private static final int SESSION_TIMEOUT_SECONDS = 10;
    private static final int SEND_TIMEOUT_SECONDS = 30;

    private final int account;
    private final long userId;
    private final CompletableFuture<AetherPairing.Sent> sent = new CompletableFuture<>();
    private volatile int sendingToken;

    /** @param userId whose account it is: the slot of the account may get another one */
    TelegramPairing(int account, long userId) {
        this.account = account;
        this.userId = userId;
    }

    @Override
    public String sessionRef() {
        CompletableFuture<String> ref = new CompletableFuture<>();
        int token = connections().sendRequest(new TL_account.getAuthorizations(), (response, error) -> ref.complete(currentSession(response)));
        try {
            return ref.get(SESSION_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            connections().cancelRequest(token, true);
            return null;
        }
    }

    private String currentSession(TLObject response) {
        if (response instanceof TL_account.authorizations) {
            for (TLRPC.TL_authorization session : ((TL_account.authorizations) response).authorizations) {
                if (session.current) {
                    return AetherSessionRef.of(userId, session.date_created, session.api_id);
                }
            }
        }
        return null;
    }

    @Override
    public AetherPairing.Sent start(String bot, String startParam) {
        AndroidUtilities.runOnUIThread(() -> resolve(bot, startParam));
        try {
            return sent.get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            // From here on nothing goes out anymore: the person reads that the code wasn't delivered
            if (!sent.complete(AetherPairing.Sent.FAILED)) {
                return sent.join();
            }
            if (sendingToken != 0) {
                connections().cancelRequest(sendingToken, true);
            }
            return AetherPairing.Sent.FAILED;
        }
    }

    private void resolve(String bot, String startParam) {
        controller().getUserNameResolver().resolve(bot, peerId -> {
            TLRPC.User user = peerId != null && peerId > 0 ? controller().getUser(peerId) : null;
            if (user == null || !user.bot) {
                FileLog.e("aether: the bot isn't found");
                sent.complete(AetherPairing.Sent.FAILED);
                return;
            }
            checkBlocked(user, blocked -> {
                if (blocked) {
                    sent.complete(AetherPairing.Sent.BOT_BLOCKED);
                } else {
                    checkChat(user.id, exists -> send(user, startParam, exists));
                }
            });
        });
    }

    /** Telegram takes the message to a blocked bot without an error, but the person didn't want to write to it. */
    private void checkBlocked(TLRPC.User bot, Utilities.Callback<Boolean> callback) {
        TLRPC.TL_users_getFullUser req = new TLRPC.TL_users_getFullUser();
        req.id = controller().getInputUser(bot);
        connections().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() ->
                callback.run(response instanceof TLRPC.TL_users_userFull && ((TLRPC.TL_users_userFull) response).full_user.blocked)),
                ConnectionsManager.RequestFlagFailOnServerErrors);
    }

    /** A chat that isn't on this phone yet may still be on Telegram's side, and its history must not be lost. */
    private void checkChat(long botId, Utilities.Callback<Boolean> callback) {
        if (controller().dialogs_dict.get(botId) != null) {
            callback.run(true);
            return;
        }
        MessagesStorage.getInstance(account).hasBotConversation(botId, found -> {
            if (Boolean.TRUE.equals(found)) {
                callback.run(true);
                return;
            }
            TLRPC.TL_messages_getPeerDialogs req = new TLRPC.TL_messages_getPeerDialogs();
            TLRPC.TL_inputDialogPeer peer = new TLRPC.TL_inputDialogPeer();
            peer.peer = controller().getInputPeer(botId);
            req.peers.add(peer);
            connections().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() ->
                    callback.run(!(response instanceof TLRPC.TL_messages_peerDialogs) || hasHistory((TLRPC.TL_messages_peerDialogs) response))));
        });
    }

    private static boolean hasHistory(TLRPC.TL_messages_peerDialogs dialogs) {
        for (TLRPC.Dialog dialog : dialogs.dialogs) {
            if (dialog.top_message != 0 || dialog.read_inbox_max_id > 0 || dialog.read_outbox_max_id > 0) {
                return true;
            }
        }
        return false;
    }

    private void send(TLRPC.User bot, String startParam, boolean chatExists) {
        if (sent.isDone()) {
            return;
        }
        if (UserConfig.getInstance(account).getClientUserId() != userId) {
            sent.complete(AetherPairing.Sent.FAILED);
            return;
        }
        // Not sendBotStart: it may ask which account to use, and it doesn't tell about errors
        TLRPC.TL_messages_startBot req = new TLRPC.TL_messages_startBot();
        req.bot = controller().getInputUser(bot);
        req.peer = controller().getInputPeer(bot.id);
        req.start_param = startParam;
        req.random_id = Utilities.random.nextLong();
        sendingToken = connections().sendRequest(req, (response, error) -> {
            if (response instanceof TLRPC.Updates) {
                hide((TLRPC.Updates) response, req.random_id, bot.id, chatExists);
                sent.complete(AetherPairing.Sent.OK);
            } else {
                boolean blocked = error != null && ("YOU_BLOCKED_USER".equals(error.text) || "USER_IS_BLOCKED".equals(error.text));
                sent.complete(blocked ? AetherPairing.Sent.BOT_BLOCKED : AetherPairing.Sent.FAILED);
            }
        }, ConnectionsManager.RequestFlagFailOnServerErrors);
    }

    /** Takes the message out of the answer, so the chat never shows it, and deletes it. The bot has it already. */
    private void hide(TLRPC.Updates updates, long randomId, long botId, boolean chatExists) {
        int messageId = 0;
        if (updates instanceof TLRPC.TL_updateShortSentMessage) {
            messageId = updates.id;
            controller().processNewDifferenceParams(-1, updates.pts, updates.date, updates.pts_count);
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
                    controller().processNewDifferenceParams(-1, newMessage.pts, -1, newMessage.pts_count);
                }
            }
            controller().processUpdates(updates, false);
        }
        if (messageId == 0) {
            // The bot deletes the message too, only later
            FileLog.e("aether: the message to the bot has no ID");
            return;
        }
        int id = messageId;
        AndroidUtilities.runOnUIThread(() -> {
            if (chatExists) {
                deleteMessage(botId, id, false);
            } else {
                deleteChat(botId, id);
            }
        });
    }

    private void deleteMessage(long botId, int id, boolean onlyHere) {
        controller().deleteMessages(new ArrayList<>(Collections.singletonList(id)), null, null, botId, 0, true, 0, onlyHere);
    }

    /** Not deleteDialog: it would also take what the bot may have written meanwhile. */
    private void deleteChat(long botId, int messageId) {
        TLRPC.TL_messages_deleteHistory req = new TLRPC.TL_messages_deleteHistory();
        req.peer = controller().getInputPeer(botId);
        req.max_id = messageId;
        req.revoke = true;
        connections().sendRequest(req, (response, error) -> {
            if (response instanceof TLRPC.TL_messages_affectedHistory) {
                TLRPC.TL_messages_affectedHistory affected = (TLRPC.TL_messages_affectedHistory) response;
                controller().processNewDifferenceParams(-1, affected.pts, -1, affected.pts_count);
            }
            AndroidUtilities.runOnUIThread(() -> {
                // Telegram may have brought the message another way before it was deleted
                TLRPC.Dialog dialog = controller().dialogs_dict.get(botId);
                if (dialog != null && dialog.top_message == messageId) {
                    deleteMessage(botId, messageId, true);
                    controller().deleteDialog(botId, 3);
                }
            });
        });
    }

    private MessagesController controller() {
        return MessagesController.getInstance(account);
    }

    private ConnectionsManager connections() {
        return ConnectionsManager.getInstance(account);
    }
}
