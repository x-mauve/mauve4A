package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.TextViewCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.LoadingSpan;

/** The logo with a title and an optional text under it, centered. */
final class AetherHeaderView extends LinearLayout {

    private static final int MAX_TEXT_WIDTH = 340;
    private static final int LOADING_WIDTH = 180;

    private final Theme.ResourcesProvider resourcesProvider;
    private final AetherLogoView logoView;
    private final TextView titleView;
    private final TextView textView;

    AetherHeaderView(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        logoView = new AetherLogoView(context, resourcesProvider);
        addView(logoView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        titleView = createText(context, 24, 30, AndroidUtilities.bold(), Theme.key_windowBackgroundWhiteBlackText);
        // A screen reader says when the state changes by itself
        titleView.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(titleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 24, 0, 24, 0));
        textView = createText(context, 15, 21, Typeface.DEFAULT, Theme.key_windowBackgroundWhiteGrayText2);
        textView.setMaxWidth(dp(MAX_TEXT_WIDTH));
        addView(textView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 24, 6, 24, 0));
    }

    private TextView createText(Context context, int size, int lineHeight, Typeface typeface, int colorKey) {
        TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        TextViewCompat.setLineHeight(view, dp(lineHeight));
        view.setTypeface(typeface);
        view.setGravity(Gravity.CENTER_HORIZONTAL);
        // Centered text looks broken with a single word on its last line
        view.setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED);
        ThemeBind.textColor(view, colorKey, resourcesProvider);
        return view;
    }

    /**
     * @param top    from the status bar to the logo, in dp
     * @param title  from the logo to the title, in dp
     * @param bottom under the last text, in dp
     */
    void setDistances(int top, int title, int bottom) {
        setPadding(0, dp(top - AetherLogoView.MARGIN), 0, dp(bottom));
        LayoutParams params = (LayoutParams) titleView.getLayoutParams();
        params.topMargin = dp(title - AetherLogoView.MARGIN);
        titleView.setLayoutParams(params);
    }

    void setTexts(CharSequence title, CharSequence text) {
        titleView.setText(title);
        textView.setText(text);
        textView.setVisibility(TextUtils.isEmpty(text) ? GONE : VISIBLE);
    }

    /** A shimmer in place of the text until it is known. */
    void setTextLoading() {
        SpannableString text = new SpannableString("…");
        text.setSpan(new LoadingSpan(textView, dp(LOADING_WIDTH), 0, resourcesProvider), 0, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        textView.setText(text);
        textView.setVisibility(VISIBLE);
    }

    void setBadge(int icon, boolean red) {
        logoView.setBadge(icon, red);
    }

    void setLoading(boolean loading) {
        logoView.setLoading(loading);
    }
}
