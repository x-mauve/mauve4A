package app.exteraless.privatechats;

import android.os.Bundle;

import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.MediaActivity;
import org.telegram.ui.Components.SharedMediaLayout;

import app.exteraless.OpenExteraConfig;

/**
 * Saved Messages can be hidden with a plain switch, for all accounts and without a phrase.
 * Saving and forwarding there keep working.
 */
public final class SavedMessages {

    private SavedMessages() {
    }

    public static boolean isHidden() {
        return OpenExteraConfig.hideSavedMessages();
    }

    public static void setHidden(boolean hidden) {
        if (hidden == isHidden()) {
            return;
        }
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            if (UserConfig.getInstance(account).isClientActivated()) {
                // Remembers what was hidden before, which is what the update compares with
                PrivateChats.getInstance(account).isActive();
            }
        }
        OpenExteraConfig.hideSavedMessages.setConfigBool(hidden);
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            if (UserConfig.getInstance(account).isClientActivated()) {
                PrivateChats.getInstance(account).onHiddenChatsChanged();
            }
        }
    }

    public static void open(BaseFragment from) {
        final long selfId = from.getUserConfig().getClientUserId();
        final Bundle args = new Bundle();
        if (from.getMessagesController().savedViewAsChats) {
            args.putLong("dialog_id", selfId);
            args.putInt("type", MediaActivity.TYPE_MEDIA);
            args.putInt("start_from", SharedMediaLayout.TAB_SAVED_DIALOGS);
            from.presentFragment(new MediaActivity(args, null));
        } else {
            args.putLong("user_id", selfId);
            from.presentFragment(new ChatActivity(args));
        }
    }
}
