package app.exteraless.updater;

import android.content.Context;
import android.text.TextUtils;

import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.LaunchActivity;

import app.exteraless.general.GeneralConfig;
import app.exteraless.orbit.Orbit;
import app.exteraless.orbit.OrbitConfig;

/**
 * Asks to update when Orbit no longer supports this version of mauve.
 *
 * Below the recommended version it is a dialog, shown once per recommended version.
 * Below the minimum one Orbit features are off and the chat list keeps a banner.
 * Messaging works either way.
 */
public final class SupportedVersions {

    private static final String KEY_PROMPTED = "OEOrbitPromptedVersion";

    private static boolean observing;

    private SupportedVersions() {
    }

    /** Whether the banner has to stay in the chat list. */
    public static boolean isUpdateRequired() {
        return Orbit.isBelowMinimumVersion();
    }

    public static void openRelease(Context context) {
        OrbitConfig config = Orbit.config();
        Browser.openUrl(context, config != null && config.releaseUrl != null ? config.releaseUrl : GitHubUpdater.RELEASES_URL);
    }

    /** Call when the app comes to the foreground. Waits for the next time if something else is on the screen. */
    public static void onResume() {
        if (!observing) {
            observing = true;
            NotificationCenter.getGlobalInstance().addObserver((id, account, args) -> suggestUpdate(), NotificationCenter.orbitConfigDidLoad);
        }
        suggestUpdate();
    }

    private static void suggestUpdate() {
        OrbitConfig config = Orbit.config();
        if (config == null || config.recommended == null || BuildConfig.VERSION_CODE >= config.recommended.code || isUpdateRequired()
                || GeneralConfig.getPreferences().getInt(KEY_PROMPTED, 0) == config.recommended.code) {
            return;
        }
        BaseFragment fragment = LaunchActivity.getSafeLastFragment();
        if (fragment == null || fragment.getParentActivity() == null || SharedConfig.appLocked
                || fragment.getVisibleDialog() != null || BaseFragment.hasSheets(fragment)) {
            return;
        }
        String version = TextUtils.isEmpty(config.recommended.name)
                ? LocaleController.getString(R.string.OpenExtera) : MauveVersion.displayName(config.recommended.name);
        AlertDialog dialog = new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider())
                .setTitle(LocaleController.getString(R.string.OEUpdateRecommendedTitle))
                .setMessage(LocaleController.formatString(R.string.OEUpdateRecommendedText, version))
                .setPositiveButton(LocaleController.getString(R.string.OEUpdateInstall), (d, which) -> openRelease(fragment.getContext()))
                .setNegativeButton(LocaleController.getString(R.string.OEUpdateLater), null)
                .create();
        if (fragment.showDialog(dialog) != null) {
            GeneralConfig.getPreferences().edit().putInt(KEY_PROMPTED, config.recommended.code).apply();
        }
    }
}
