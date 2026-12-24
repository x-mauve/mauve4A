package app.exteraless.aether.ui;

import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;

import androidx.core.content.ContextCompat;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;

import app.exteraless.aether.AetherConnector;
import app.exteraless.aether.AetherFormat;

/** Says that something needs a higher plan and leads to the store. */
public final class AetherPlanBulletin {

    private AetherPlanBulletin() {
    }

    /** "Available from Pro", or a way out when the server didn't name the plan. */
    static CharSequence availableFrom(String tier) {
        return tier.isEmpty() ? getString(R.string.OEAetherOtherPlans) : formatString(R.string.OEAetherAvailableFrom, AetherFormat.planName(tier));
    }

    /** @param link of the store, null for no button */
    public static void show(BaseFragment fragment, CharSequence text, String link) {
        if (!BulletinFactory.canShowBulletin(fragment)) {
            return;
        }
        Drawable lock = ContextCompat.getDrawable(fragment.getContext(), R.drawable.aether_lock_24).mutate();
        lock.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_undo_infoColor, fragment.getResourceProvider()), PorterDuff.Mode.SRC_IN));
        BulletinFactory factory = BulletinFactory.of(fragment);
        (link == null ? factory.createSimpleBulletin(lock, text)
                : factory.createSimpleBulletin(lock, text, getString(R.string.OEAetherStore),
                () -> AetherConnector.openLink(fragment, fragment.getCurrentAccount(), link))).show();
    }
}
