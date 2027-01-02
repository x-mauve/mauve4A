package app.exteraless.keyring.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.PorterDuff;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

/** Small pieces that more than one window of Keyring has. */
final class KeyringViews {

    private KeyringViews() {
    }

    /**
     * A rounded box with an icon and a text.
     *
     * @param backgroundKey what the box lies on
     * @param red           a warning, else a note in the accent
     */
    static View note(Context context, Theme.ResourcesProvider resourcesProvider, int icon, CharSequence text,
                     int backgroundKey, boolean red) {
        int card = Theme.getColor(backgroundKey, resourcesProvider);
        int color = Theme.getColor(red ? Theme.key_text_RedRegular : Theme.key_featuredStickers_addButton, resourcesProvider);
        boolean rtl = LocaleController.isRTL;

        ImageView iconView = new ImageView(context);
        iconView.setScaleType(ImageView.ScaleType.CENTER);
        iconView.setImageResource(icon);
        iconView.setColorFilter(color, PorterDuff.Mode.SRC_IN);
        TextView textView = new TextView(context);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        textView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
        textView.setGravity(rtl ? Gravity.RIGHT : Gravity.LEFT);
        textView.setLineSpacing(dp(2), 1f);
        textView.setText(text);

        LinearLayout box = new LinearLayout(context);
        box.setPadding(dp(18), dp(16), dp(18), dp(16));
        box.setBackground(Theme.createRoundRectDrawable(dp(20),
                red ? KeyringColors.redSoft(card, color) : KeyringColors.soft(card, color)));
        LinearLayout.LayoutParams textParams = LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f,
                Gravity.NO_GRAVITY, rtl ? 0 : 16, 0, rtl ? 16 : 0, 0);
        if (rtl) {
            box.addView(textView, textParams);
            box.addView(iconView, LayoutHelper.createLinear(24, 24));
        } else {
            box.addView(iconView, LayoutHelper.createLinear(24, 24));
            box.addView(textView, textParams);
        }
        return box;
    }
}
