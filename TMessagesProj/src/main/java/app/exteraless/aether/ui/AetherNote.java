package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

import androidx.core.widget.TextViewCompat;

import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;

/** The small gray text under a section or a button. */
final class AetherNote {

    private AetherNote() {
    }

    static TextView create(Context context, Theme.ResourcesProvider resourcesProvider) {
        TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        TextViewCompat.setLineHeight(view, dp(19));
        view.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        ThemeBind.textColor(view, Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider);
        return view;
    }
}
