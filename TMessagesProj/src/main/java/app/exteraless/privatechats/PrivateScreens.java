package app.exteraless.privatechats;

import android.os.Bundle;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.INavigationLayout;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.LaunchActivity;

/** Puts the open private folder on the screen. */
public final class PrivateScreens {

    private PrivateScreens() {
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
}
