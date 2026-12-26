package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.TextViewCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.LoadingSpan;

import java.util.HashSet;

import app.exteraless.aether.AetherFormat;
import app.exteraless.aether.AetherLimits;
import app.exteraless.aether.AetherOverview;

/** The account in numbers, under the logo of the page. */
final class AetherNumbersView extends LinearLayout implements Theme.Colorable {

    private final Theme.ResourcesProvider resourcesProvider;
    private final Column plan;
    private final Column balance;
    private final Column deleted;
    private final TextView archiveView;
    private final AetherBarView barView;
    private AetherOverview overview;

    AetherNumbersView(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setOrientation(VERTICAL);
        setPadding(dp(24), dp(20), dp(24), dp(16));

        LinearLayout columns = new LinearLayout(context);
        plan = new Column(context);
        balance = new Column(context);
        deleted = new Column(context);
        boolean rtl = LocaleController.isRTL;
        columns.addView(rtl ? deleted : plan, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        addLine(context, columns);
        columns.addView(balance, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        addLine(context, columns);
        columns.addView(rtl ? plan : deleted, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        addView(columns, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextView titleView = createText(context, 15, Theme.key_windowBackgroundWhiteBlackText);
        titleView.setText(getString(R.string.OEAetherArchive));
        titleView.setGravity(rtl ? Gravity.RIGHT : Gravity.LEFT);
        archiveView = createText(context, 15, Theme.key_windowBackgroundWhiteGrayText2);
        archiveView.setSingleLine(true);
        addView(AetherLimitCell.line(context, titleView, archiveView), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 24, 0, 0));
        barView = new AetherBarView(context, resourcesProvider, true);
        addView(barView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, AetherBarView.BIG_HEIGHT, 0, 8, 0, 0));
    }

    private void addLine(Context context, LinearLayout columns) {
        View line = new View(context);
        // The color of dividers is clear with the Segments style and the same as the background in a black theme
        ThemeBind.backgroundColor(line, ThemeBind.blend(Theme.key_windowBackgroundGray, Theme.key_windowBackgroundWhiteGrayText2, 0.25f), resourcesProvider);
        columns.addView(line, LayoutHelper.createLinear(1, LayoutHelper.MATCH_PARENT));
    }

    private TextView createText(Context context, int size, int colorKey) {
        TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        ThemeBind.textColor(view, colorKey, resourcesProvider);
        return view;
    }

    /**
     * @param overview     null while there is nothing to show yet
     * @param deletedCount deleted messages on this phone, null while nobody knows
     */
    void bind(AetherOverview overview, Integer deletedCount, boolean animated) {
        boolean first = this.overview == null;
        this.overview = overview;
        if (overview == null) {
            plan.set(loading(plan.valueView, 40), loading(plan.labelView, 64));
            balance.set(loading(balance.valueView, 48), getString(R.string.OEAetherBalance));
            deleted.set(deletedValue(deletedCount), getString(R.string.OEAetherDeletedCount));
            archiveView.setText(loading(archiveView, 110));
            barView.setVisibility(VISIBLE);
            barView.setPart(0, false);
            return;
        }
        plan.set(AetherFormat.planName(overview.plan.tier), AetherText.planEnd(overview.plan.until));
        balance.set(AetherFormat.money(overview.balanceCents), getString(R.string.OEAetherBalance));
        deleted.set(deletedValue(deletedCount), getString(R.string.OEAetherDeletedCount));
        AetherLimits.Row messages = AetherLimits.row(overview, AetherLimits.MESSAGES);
        boolean bar = messages != null && messages.isCounted() && !messages.isUnlimited();
        barView.setVisibility(bar ? VISIBLE : GONE);
        if (bar) {
            barView.setPart(messages.part(), animated && !first);
        }
        updateColors();
    }

    private CharSequence deletedValue(Integer count) {
        return count != null ? AetherText.number(count) : loading(deleted.valueView, 32);
    }

    private CharSequence loading(TextView view, int width) {
        SpannableString text = new SpannableString("…");
        text.setSpan(new LoadingSpan(view, dp(width), 0, resourcesProvider), 0, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text;
    }

    @Override
    public void updateColors() {
        if (overview == null) {
            return;
        }
        AetherLimits.Row messages = AetherLimits.row(overview, AetherLimits.MESSAGES);
        archiveView.setText(messages != null && messages.isCounted() ? AetherText.value(messages, true, resourcesProvider) : AetherText.number(overview.archive.messages));
    }

    @Override
    public void addColorKeys(HashSet<Integer> colors) {
        colors.add(Theme.key_windowBackgroundWhiteValueText);
    }

    /** A number with a word under it. A long one shrinks. */
    private final class Column extends LinearLayout {

        final TextView valueView;
        final TextView labelView;

        Column(Context context) {
            super(context);
            setOrientation(VERTICAL);
            valueView = createLine(context, 20, 12, AndroidUtilities.bold(), Theme.key_windowBackgroundWhiteBlackText);
            addView(valueView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 26, 4, 0, 4, 0));
            labelView = createLine(context, 13, 10, Typeface.DEFAULT, Theme.key_windowBackgroundWhiteGrayText2);
            addView(labelView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 18, 4, 2, 4, 0));
            // Read together, the number first
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            valueView.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            labelView.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        private TextView createLine(Context context, int size, int minSize, Typeface typeface, int colorKey) {
            TextView view = createText(context, size, colorKey);
            view.setTypeface(typeface);
            view.setGravity(Gravity.CENTER);
            view.setIncludeFontPadding(false);
            view.setMaxLines(1);
            view.setEllipsize(TextUtils.TruncateAt.END);
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(view, minSize, size, 1, TypedValue.COMPLEX_UNIT_DIP);
            return view;
        }

        void set(CharSequence value, CharSequence label) {
            valueView.setText(value);
            labelView.setText(label);
            setContentDescription(overview != null ? value + " " + label : null);
        }
    }
}
