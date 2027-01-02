package app.exteraless.keyring.ui;

import android.view.View;
import android.view.Window;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FlagSecureReason;

final class KeyringWindows {

    private KeyringWindows() {
    }

    /** No screenshots, no recording and no preview in the recent apps. Call it before the window is shown. */
    static void secure(Window window) {
        // Enforced, because the plain flag goes away with the next reason that ends
        FlagSecureReason reason = new FlagSecureReason(window, () -> true, true);
        reason.attach();
        View decor = window.getDecorView();
        decor.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                reason.attach();
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                // Changing the flags of a window that is being removed fails
                AndroidUtilities.runOnUIThread(() -> {
                    if (!decor.isAttachedToWindow()) {
                        reason.detach();
                    }
                });
            }
        });
    }
}
