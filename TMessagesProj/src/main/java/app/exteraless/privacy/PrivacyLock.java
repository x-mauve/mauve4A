package app.exteraless.privacy;

import static org.telegram.messenger.LocaleController.getString;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.INavigationLayout;
import org.telegram.ui.LaunchActivity;

import app.exteraless.OpenExteraConfig;
import app.exteraless.settings.OpenExteraPrivacyActivity;

/** Asks for the screen lock of the device before the Privacy settings open, wherever they open from. */
public final class PrivacyLock {

    private static BaseFragment confirmed;

    private PrivacyLock() {
    }

    /** True when the screen has to wait. It opens by itself once the owner is confirmed. */
    public static boolean intercept(LaunchActivity activity, INavigationLayout layout, INavigationLayout.NavigationParams params) {
        final BaseFragment fragment = params.fragment;
        if (!(fragment instanceof OpenExteraPrivacyActivity) || !OpenExteraConfig.protectPrivacy() || fragment == confirmed) {
            return false;
        }
        // Removing the screen lock takes its PIN, so without one there is nobody to keep out
        if (!DeviceLock.isSet(activity)) {
            return false;
        }
        final BaseFragment anchor = layout.getLastFragment();
        DeviceLock.confirm(activity, getString(R.string.OEProtectPrivacyPrompt), () -> {
            if (layout.getLastFragment() != anchor) {
                return;
            }
            confirmed = fragment;
            try {
                layout.presentFragment(params);
            } finally {
                confirmed = null;
            }
        });
        return true;
    }
}
