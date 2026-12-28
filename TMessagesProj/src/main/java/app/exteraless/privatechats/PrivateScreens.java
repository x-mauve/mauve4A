package app.exteraless.privatechats;

import android.os.Bundle;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.voip.VoIPService;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.INavigationLayout;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.MainTabsActivity;
import org.telegram.ui.PhotoViewer;
import org.telegram.ui.ProfileActivity;
import org.telegram.ui.Stories.StoryViewer;
import org.telegram.ui.TopicsFragment;

import java.util.ArrayList;
import java.util.List;

/** Everything the open private folder has on the screen. */
public final class PrivateScreens {

    private static final long RETRY_DELAY_MS = 200;

    private static boolean folderIdTyped;

    private PrivateScreens() {
    }

    /** Whether the search field holds the ID of a private folder. */
    public static void setFolderIdTyped(boolean typed) {
        if (folderIdTyped != typed) {
            folderIdTyped = typed;
            updateSecureFlag();
        }
    }

    public static boolean mustHideFromCapture() {
        return folderIdTyped || PrivateChats.isAnyOpen();
    }

    public static void openFolder(BaseFragment from) {
        final Bundle args = new Bundle();
        args.putInt("folderId", PrivateChats.FOLDER_ID);
        final DialogsActivity folder = new DialogsActivity(args);
        final LaunchActivity activity = LaunchActivity.instance;
        if (!AndroidUtilities.isTablet() || activity == null) {
            from.presentFragment(folder);
            return;
        }
        // On tablets chat lists live in the main layout, and settings lie over it
        activity.getActionBarLayout().presentFragment(folder);
        final INavigationLayout layers = activity.getLayersActionBarLayout();
        if (layers != null && !layers.getFragmentStack().isEmpty()) {
            while (layers.getFragmentStack().size() > 1) {
                layers.removeFragmentFromStack(layers.getFragmentStack().get(0));
            }
            layers.closeLastFragment(true);
        }
    }

    /** A private screen, or a screen of a chat from a private folder. */
    public static boolean isPrivate(BaseFragment fragment) {
        if (fragment instanceof PrivateScreen && ((PrivateScreen) fragment).isPrivateScreen()) {
            return true;
        }
        final long dialogId;
        if (fragment instanceof ChatActivity) {
            dialogId = ((ChatActivity) fragment).getDialogId();
        } else if (fragment instanceof ProfileActivity) {
            dialogId = ((ProfileActivity) fragment).getDialogId();
        } else if (fragment instanceof TopicsFragment) {
            dialogId = ((TopicsFragment) fragment).getDialogId();
        } else {
            return false;
        }
        return PrivateChats.getInstance(fragment.getCurrentAccount()).isPrivate(dialogId);
    }

    /** Something in the folder is playing, or there is a call with one of its chats. */
    static boolean isBusy(int account) {
        final PrivateChats chats = PrivateChats.getInstance(account);
        final MediaController media = MediaController.getInstance();
        if (!media.isMessagePaused() && isInFolder(chats, account, media.getPlayingMessageObject())) {
            return true;
        }
        if (isPlaying(PhotoViewer.getPipInstance(), chats, account)
                || PhotoViewer.hasInstance() && PhotoViewer.getInstance().isVisible() && isPlaying(PhotoViewer.getInstance(), chats, account)) {
            return true;
        }
        final VoIPService call = VoIPService.getSharedInstance();
        if (call == null || call.getAccount() != account) {
            return false;
        }
        return call.getUser() != null && chats.isInOpenFolder(call.getUser().id)
                || call.getChat() != null && chats.isInOpenFolder(-call.getChat().id);
    }

    private static boolean isPlaying(PhotoViewer viewer, PrivateChats chats, int account) {
        return viewer != null && viewer.isVideoPlaying() && isInFolder(chats, account, viewer.getCurrentMessageObject());
    }

    private static boolean isInFolder(PrivateChats chats, int account, MessageObject message) {
        return message != null && message.currentAccount == account && chats.isInOpenFolder(message.getDialogId());
    }

    private static boolean isPrivate(MessageObject message) {
        return message != null && PrivateChats.getInstance(message.currentAccount).isPrivate(message.getDialogId());
    }

    static void updateSecureFlag() {
        if (LaunchActivity.instance != null) {
            LaunchActivity.instance.updatePrivateFolderSecureFlag();
        }
    }

    static void close(int account) {
        final LaunchActivity activity = LaunchActivity.instance;
        if (activity != null) {
            StoryViewer.closeGlobalInstances();
            for (INavigationLayout sheet : new ArrayList<>(activity.sheetFragmentsStack)) {
                final BottomSheet bottomSheet = sheet.getBottomSheet();
                if (bottomSheet != null) {
                    bottomSheet.dismiss();
                }
            }
        }
        removeScreens(account);
    }

    private static void stopPlayback() {
        final MediaController media = MediaController.getInstance();
        if (isPrivate(media.getPlayingMessageObject())) {
            media.cleanupPlayer(true, true);
            // Music that a voice message interrupted comes back, and it can be from a hidden chat too
            if (isPrivate(media.getPlayingMessageObject())) {
                media.cleanupPlayer(true, true);
            }
        }
        final PhotoViewer pip = PhotoViewer.getPipInstance();
        if (pip != null && isPrivate(pip.getCurrentMessageObject())) {
            pip.destroyPhotoViewer();
        }
    }

    private static void removeScreens(int account) {
        if (PrivateChats.getInstance(account).isOpen()) {
            return;
        }
        boolean done = closePhotoViewer();
        // After the viewer, which can hand its video over to the chat
        stopPlayback();
        final LaunchActivity activity = LaunchActivity.instance;
        if (activity == null) {
            return;
        }
        done &= removeScreens(activity.getActionBarLayout(), true);
        if (AndroidUtilities.isTablet()) {
            done &= removeScreens(activity.getRightActionBarLayout(), false);
            done &= removeScreens(activity.getLayersActionBarLayout(), false);
        }
        if (!done) {
            // Screens that are being swiped or animated can't be removed right away
            AndroidUtilities.runOnUIThread(() -> removeScreens(account), RETRY_DELAY_MS);
        }
    }

    private static boolean closePhotoViewer() {
        if (PhotoViewer.hasInstance() && PhotoViewer.getInstance().isVisible()) {
            // Closes an open photo editor as well
            PhotoViewer.getInstance().closePhoto(false, true);
            return !PhotoViewer.getInstance().isVisible();
        }
        return true;
    }

    /** Removes the first private screen and all above it. False when some are still there. */
    private static boolean removeScreens(INavigationLayout layout, boolean main) {
        if (layout == null) {
            return true;
        }
        final List<BaseFragment> stack = layout.getFragmentStack();
        int first = 0;
        while (first < stack.size() && !isPrivate(stack.get(first))) {
            first++;
        }
        if (first == stack.size()) {
            return true;
        }
        if (first == 0 && main) {
            // Without a screen to go back to the app would finish
            if (!layout.addFragmentToStack(new MainTabsActivity(), 0)) {
                return false;
            }
            first = 1;
        }
        boolean removed = true;
        while (removed && stack.size() > first) {
            final int size = stack.size();
            final BaseFragment fragment = stack.get(first);
            fragment.dismissCurrentDialog();
            layout.removeFragmentFromStack(fragment, true);
            removed = stack.size() < size;
        }
        if (!LaunchActivity.isResumed) {
            // The screen below was resumed, although the app is in the background
            layout.onPause();
        }
        return removed;
    }
}
