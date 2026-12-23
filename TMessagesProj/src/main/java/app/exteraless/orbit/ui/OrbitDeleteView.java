package app.exteraless.orbit.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;

/** Says what deleting the data does before the red button is pressed. */
final class OrbitDeleteView extends LinearLayout {

    OrbitDeleteView(Context context, Theme.ResourcesProvider resourcesProvider, Runnable onDelete) {
        super(context);
        setOrientation(VERTICAL);
        setPadding(dp(18), dp(18), dp(18), dp(18));

        addText(context, resourcesProvider, R.string.OEOrbitDeleteAsk, 16, Theme.key_windowBackgroundWhiteBlackText, 0);
        addText(context, resourcesProvider, R.string.OEOrbitDeleteText, 14, Theme.key_windowBackgroundWhiteGrayText2, 4);
        addText(context, resourcesProvider, R.string.OEOrbitDeleteOthers, 14, Theme.key_windowBackgroundWhiteGrayText2, 8);

        TextView button = new TextView(context);
        button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        button.setTypeface(AndroidUtilities.bold());
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(true);
        button.setEllipsize(TextUtils.TruncateAt.END);
        button.setPadding(dp(20), 0, dp(20), 0);
        button.setText(getString(R.string.OEOrbitDeleteAll));
        ThemeBind.textColor(button, Theme.key_featuredStickers_buttonText, resourcesProvider);
        ThemeBind.selectorBackground(button,
                Theme.AdaptiveRipple.filledRect(Theme.getColor(Theme.key_fill_RedNormal, resourcesProvider), ExteraConfig.getPillRadius(24)),
                ThemeBind.of(Theme.key_fill_RedNormal), ThemeBind.adaptiveRipple(Theme.key_fill_RedNormal), resourcesProvider);
        button.setOnClickListener(v -> onDelete.run());
        addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 16, 0, 0));
    }

    private void addText(Context context, Theme.ResourcesProvider resourcesProvider, int text, int size, int color, int top) {
        TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        view.setLineSpacing(dp(2), 1f);
        view.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        view.setText(getString(text));
        ThemeBind.textColor(view, color, resourcesProvider);
        addView(view, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, top, 0, 0));
    }
}
