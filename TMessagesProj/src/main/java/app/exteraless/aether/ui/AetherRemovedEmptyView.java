package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.TextViewCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;

/** Says what removing is while nothing is removed. */
final class AetherRemovedEmptyView extends LinearLayout {

    private static final int CIRCLE = 88;
    private static final int ICON = 40;

    private final Theme.ResourcesProvider resourcesProvider;

    AetherRemovedEmptyView(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setPadding(dp(36), dp(64), dp(36), dp(56));

        ImageView iconView = new ImageView(context);
        int inset = dp((CIRCLE - ICON) / 2f);
        iconView.setPadding(inset, inset, inset, inset);
        iconView.setImageResource(R.drawable.aether_removed_24);
        iconView.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        ThemeBind.colorFilter(iconView, Theme.key_featuredStickers_addButton, resourcesProvider, PorterDuff.Mode.SRC_IN);
        Drawable circle = Theme.createCircleDrawable(dp(CIRCLE), 0xFFFFFFFF);
        ThemeBind.drawableColorFilter(iconView, circle, ThemeBind.blend(Theme.key_windowBackgroundWhite, Theme.key_featuredStickers_addButton, 0.12f),
                resourcesProvider, PorterDuff.Mode.SRC_IN);
        iconView.setBackground(circle);
        addView(iconView, LayoutHelper.createLinear(CIRCLE, CIRCLE));

        addView(createText(context, R.string.OEAetherRemovedNone, 20, 26, AndroidUtilities.bold(), Theme.key_windowBackgroundWhiteBlackText),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 20, 0, 0));
        addView(createText(context, R.string.OEAetherRemovedNoneInfo, 15, 21, Typeface.DEFAULT, Theme.key_windowBackgroundWhiteGrayText2),
                LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));
    }

    private TextView createText(Context context, int text, int size, int lineHeight, Typeface typeface, int colorKey) {
        TextView view = new TextView(context);
        view.setText(getString(text));
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        TextViewCompat.setLineHeight(view, dp(lineHeight));
        view.setTypeface(typeface);
        view.setGravity(Gravity.CENTER_HORIZONTAL);
        // Centered text looks broken with a single word on its last line
        view.setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED);
        ThemeBind.textColor(view, colorKey, resourcesProvider);
        return view;
    }
}
