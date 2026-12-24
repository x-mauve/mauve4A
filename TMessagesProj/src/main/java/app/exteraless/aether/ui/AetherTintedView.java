package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.PorterDuff;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;
import androidx.core.widget.TextViewCompat;

import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;

import app.exteraless.appearance.AppearanceConfig;
import app.exteraless.services.ui.ServiceRowCell;

/** A card in a soft accent color for what the person should know before going on. */
final class AetherTintedView extends FrameLayout {

    private static final float ACCENT = 0.12f;

    AetherTintedView(Context context, Theme.ResourcesProvider resourcesProvider, int icon, CharSequence text) {
        super(context);
        int side = LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT;
        int color = ColorUtils.blendARGB(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider),
                Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider), ACCENT);
        ThemeBind.fillBackground(this, Theme.createRoundRectDrawable(dp(AppearanceConfig.sectionRadius()), color),
                ThemeBind.blend(Theme.key_windowBackgroundWhite, Theme.key_featuredStickers_addButton, ACCENT), resourcesProvider);

        // In line with the icon and the text of the rows above
        ImageView iconView = new ImageView(context);
        iconView.setImageResource(icon);
        ThemeBind.colorFilter(iconView, Theme.key_featuredStickers_addButton, resourcesProvider, PorterDuff.Mode.SRC_IN);
        addView(iconView, LayoutHelper.createFrame(24, 24, side | Gravity.TOP, 21, 16, 21, 0));

        TextView textView = new TextView(context);
        textView.setText(text);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        TextViewCompat.setLineHeight(textView, dp(21));
        textView.setGravity(side);
        ThemeBind.textColor(textView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        boolean rtl = LocaleController.isRTL;
        addView(textView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP,
                rtl ? 21 : ServiceRowCell.TEXT_LEFT_ROOMY, 16, rtl ? ServiceRowCell.TEXT_LEFT_ROOMY : 21, 16));
    }
}
