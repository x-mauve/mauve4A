package app.exteraless.keyring.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.PorterDuff;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.util.HashSet;

/** A row that only explains something: an icon and a text of any length. */
final class KeyringNoteCell extends LinearLayout implements Theme.Colorable {

    private final Theme.ResourcesProvider resourcesProvider;
    private final boolean red;
    private final ImageView iconView;
    private final TextView textView;

    /** @param red a warning: larger text on a tint of red */
    KeyringNoteCell(Context context, Theme.ResourcesProvider resourcesProvider, int icon, CharSequence text, boolean red) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.red = red;
        setPadding(dp(18), dp(14), dp(18), dp(14));
        boolean rtl = LocaleController.isRTL;

        iconView = new ImageView(context);
        iconView.setScaleType(ImageView.ScaleType.CENTER);
        iconView.setImageResource(icon);
        textView = new TextView(context);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, red ? 15 : 13);
        textView.setGravity(rtl ? Gravity.RIGHT : Gravity.LEFT);
        textView.setLineSpacing(dp(2), 1f);
        textView.setText(text);

        LayoutParams iconParams = LayoutHelper.createLinear(24, 24);
        LayoutParams textParams = LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f,
                Gravity.NO_GRAVITY, rtl ? 0 : 18, 0, rtl ? 18 : 0, 0);
        if (rtl) {
            addView(textView, textParams);
            addView(iconView, iconParams);
        } else {
            addView(iconView, iconParams);
            addView(textView, textParams);
        }
        updateColors();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        // The theme may have changed while the row was off the screen
        updateColors();
    }

    @Override
    public void updateColors() {
        int card = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
        int redColor = Theme.getColor(Theme.key_text_RedRegular, resourcesProvider);
        iconView.setColorFilter(red ? redColor : Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon, resourcesProvider),
                PorterDuff.Mode.SRC_IN);
        textView.setTextColor(Theme.getColor(red ? Theme.key_windowBackgroundWhiteBlackText
                : Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider));
        setBackgroundColor(red ? KeyringColors.redSoft(card, redColor) : 0);
    }

    @Override
    public void addColorKeys(HashSet<Integer> colors) {
        colors.add(Theme.key_windowBackgroundWhite);
        colors.add(Theme.key_text_RedRegular);
        colors.add(Theme.key_windowBackgroundWhiteGrayIcon);
        colors.add(Theme.key_windowBackgroundWhiteBlackText);
        colors.add(Theme.key_windowBackgroundWhiteGrayText2);
    }
}
