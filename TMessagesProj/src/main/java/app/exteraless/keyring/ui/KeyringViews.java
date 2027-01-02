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

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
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

    /** The head of a screen about protection: an icon in a circle, a title and a text. */
    static View header(Context context, Theme.ResourcesProvider resourcesProvider, int icon, CharSequence title,
                       CharSequence text) {
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER_HORIZONTAL);
        header.setPadding(dp(24), dp(20), dp(24), dp(28));

        int accent = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider);
        ImageView iconView = new ImageView(context);
        iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconView.setPadding(dp(26), dp(26), dp(26), dp(26));
        iconView.setImageResource(icon);
        iconView.setColorFilter(accent, PorterDuff.Mode.SRC_IN);
        iconView.setBackground(Theme.createCircleDrawable(dp(96), KeyringColors.soft(
                Theme.getColor(Theme.key_windowBackgroundGray, resourcesProvider), accent)));
        header.addView(iconView, LayoutHelper.createLinear(96, 96));

        TextView titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setGravity(Gravity.CENTER_HORIZONTAL);
        titleView.setText(title);
        ThemeBind.textColor(titleView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        header.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 18, 0, 0));

        TextView textView = new TextView(context);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        textView.setLineSpacing(dp(2), 1f);
        textView.setGravity(Gravity.CENTER_HORIZONTAL);
        textView.setMaxWidth(dp(340));
        textView.setText(text);
        ThemeBind.textColor(textView, Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider);
        header.addView(textView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL, 0, 6, 0, 0));
        return header;
    }

    /** Keeps a box away from the sides of a list and from the box above. */
    static View inset(View box) {
        LinearLayout inset = new LinearLayout(box.getContext());
        inset.setPadding(dp(12), dp(12), dp(12), 0);
        inset.addView(box, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return inset;
    }
}
