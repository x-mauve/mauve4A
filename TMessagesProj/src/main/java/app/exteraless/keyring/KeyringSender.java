package app.exteraless.keyring;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.util.concurrent.atomic.AtomicBoolean;

import app.exteraless.aether.AetherSentMessage;

/** Sends a phrase to the Aether bot past everything that keeps or shows messages. */
final class KeyringSender {

    interface Done {
        /** On the UI thread, exactly once. */
        void run(boolean sent);
    }

    static final class Message extends TLRPC.TL_messages_sendMessage implements QuietRequest {
        void forget() {
            message = "";
        }
    }

    private static final long TIMEOUT_MILLIS = 30_000;

    private KeyringSender() {
    }

    static Message message(TLRPC.InputPeer peer, KeyringPhrase phrase, long randomId) {
        Message message = new Message();
        message.peer = peer;
        message.message = phrase.toText();
        message.random_id = randomId;
        message.silent = true;
        message.no_webpage = true;
        return message;
    }

    /** Closes the phrase. Sends nothing if the account isn't userId's anymore. */
    static void send(int account, long userId, TLRPC.User bot, KeyringPhrase phrase, Done done) {
        Message message;
        try (phrase) {
            if (UserConfig.getInstance(account).getClientUserId() != userId) {
                FileLog.e("keyring: the account was replaced, nothing is sent");
                AndroidUtilities.runOnUIThread(() -> done.run(false));
                return;
            }
            message = message(MessagesController.getInputPeer(bot), phrase, Utilities.random.nextLong());
        }
        AtomicBoolean finished = new AtomicBoolean();
        int token = ConnectionsManager.getInstance(account).sendRequest(message, (response, error) -> {
            message.forget();
            boolean sent = response instanceof TLRPC.Updates;
            if (sent) {
                AetherSentMessage.hide(account, (TLRPC.Updates) response, message.random_id, bot.id, true);
            }
            finish(finished, sent, done);
        }, ConnectionsManager.RequestFlagFailOnServerErrors);
        AndroidUtilities.runOnUIThread(() -> {
            if (!finished.get()) {
                // Without a connection the request would wait, and go out when the bot doesn't ask anymore
                ConnectionsManager.getInstance(account).cancelRequest(token, true);
                message.forget();
                finish(finished, false, done);
            }
        }, TIMEOUT_MILLIS);
    }

    private static void finish(AtomicBoolean finished, boolean sent, Done done) {
        if (finished.compareAndSet(false, true)) {
            AndroidUtilities.runOnUIThread(() -> done.run(sent));
        }
    }
}
