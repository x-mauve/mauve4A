package app.exteraless.appearance;

import android.graphics.Bitmap;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;

/** Blurs the chat behind the open message menu instead of dimming it. */
public final class MessageMenuBlur {

    private MessageMenuBlur() {
    }

    public static boolean isEnabled(int currentAccount, Theme.ResourcesProvider resourcesProvider) {
        return AppearanceConfig.messageMenuBlur()
            && BlurredBackgroundProviderImpl.checkBlurEnabled(currentAccount, resourcesProvider);
    }

    /**
     * Cuts a snapshot of the whole screen down to the part under the view: on tablets
     * the chat takes only a part of it. Recycles the original unless it is returned.
     *
     * @return null if the snapshot doesn't cover the view, as may happen in split screen
     */
    public static Bitmap cropTo(Bitmap snapshot, View view) {
        final int[] location = new int[2];
        view.getLocationOnScreen(location);
        final float scale = (float) snapshot.getWidth() / AndroidUtilities.displaySize.x;
        final int x = Math.round(location[0] * scale);
        final int y = Math.round(location[1] * scale);
        final int width = Math.min(Math.round(view.getWidth() * scale), snapshot.getWidth() - x);
        final int height = Math.min(Math.round(view.getHeight() * scale), snapshot.getHeight() - y);
        // a pixel or two may be lost to rounding
        final boolean covered = x >= 0 && y >= 0 && width > 0 && height > 0
            && width >= view.getWidth() * scale - 2 && height >= view.getHeight() * scale - 2;
        if (covered && x == 0 && y == 0 && width == snapshot.getWidth()) {
            return snapshot;
        }
        final Bitmap cropped = covered ? Bitmap.createBitmap(snapshot, x, y, width, height) : null;
        snapshot.recycle();
        return cropped;
    }
}
