package app.exteraless.privatechats;

import static org.telegram.messenger.LocaleController.getString;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BaseFragment;

/** The way into a private folder from the list, by its ID and from the search. */
public final class FolderEntrance {

    private FolderEntrance() {
    }

    /** Opens the folder, after its phrase if it has one, and then runs opened. */
    public static void enter(BaseFragment from, PrivateFolder folder, Runnable opened) {
        final PrivateChats privateChats = PrivateChats.getInstance(from.getCurrentAccount());
        if (!folder.hasPhrase()) {
            if (privateChats.open(folder)) {
                opened.run();
            }
            return;
        }
        // The dialog doesn't name the folder: without the phrase only its ID may be known
        PrivateInputDialog.show(from, getString(R.string.OEPrivateChatsPhrase), null, null, null, (dialog, phrase) ->
                privateChats.unlock(folder, phrase, right -> {
                    if (!dialog.isShowing()) {
                        return;
                    }
                    if (right) {
                        dialog.dismiss();
                        opened.run();
                    } else {
                        dialog.fail(getString(R.string.OEPrivateChatsWrongPhrase));
                    }
                }));
    }
}
