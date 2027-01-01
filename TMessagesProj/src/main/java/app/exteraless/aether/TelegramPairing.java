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
                AetherSentMessage.hide(account, (TLRPC.Updates) response, req.random_id, bot.id, chatExists);
                sent.complete(AetherPairing.Sent.OK);
            } else {
                boolean blocked = error != null && ("YOU_BLOCKED_USER".equals(error.text) || "USER_IS_BLOCKED".equals(error.text));
                sent.complete(blocked ? AetherPairing.Sent.BOT_BLOCKED : AetherPairing.Sent.FAILED);
            }
        }, ConnectionsManager.RequestFlagFailOnServerErrors);
    }

    private MessagesController controller() {
        return MessagesController.getInstance(account);
    }

    private ConnectionsManager connections() {
        return ConnectionsManager.getInstance(account);
    }
}
