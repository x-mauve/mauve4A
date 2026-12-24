package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;
import java.util.List;

/** The prefix of the Actions: one of a few characters, all in view. */
final class AetherChipsCell extends LinearLayout {

    private static final int IN_ROW = 8;
    private static final int HEIGHT = 44;
    private static final int GAP = 4;
    private static final int RADIUS = 14;
    private static final float SOFT = 0.12f;

    private final Theme.ResourcesProvider resourcesProvider;
    private final Utilities.Callback<String> onPick;
    private final LinearLayout chipsView;
    private List<String> options = new ArrayList<>();

    AetherChipsCell(Context context, Theme.ResourcesProvider resourcesProvider, Utilities.Callback<String> onPick) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.onPick = onPick;
        setOrientation(VERTICAL);
        setPadding(dp(21), dp(14), dp(21), dp(16));
        addText(context, 16, Theme.key_windowBackgroundWhiteBlackText, R.string.OEAetherPrefix, 0);
        addText(context, 13, Theme.key_windowBackgroundWhiteGrayText2, R.string.OEAetherPrefixInfo, 2);
        chipsView = new LinearLayout(context);
        chipsView.setOrientation(VERTICAL);
        addView(chipsView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12 - GAP, 0, 0));
    }

    private void addText(Context context, int size, int colorKey, int text, int top) {
        TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        view.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        view.setText(getString(text));
        ThemeBind.textColor(view, colorKey, resourcesProvider);
        addView(view, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, top, 0, 0));
    }

    /**
     * @param changing the chosen one is on its way to the server. Another one can be tapped meanwhile, and the last one wins
     */
    void bind(List<String> options, String chosen, boolean changing) {
        if (!this.options.equals(options)) {
            this.options = new ArrayList<>(options);
            createChips();
        }
        for (int i = 0; i < options.size(); i++) {
            Chip chip = chipsView.findViewWithTag(i);
            chip.setChosen(options.get(i).equals(chosen));
        }
        chipsView.setAlpha(changing ? 0.5f : 1f);
    }

    private void createChips() {
        chipsView.removeAllViews();
        for (int start = 0; start < options.size(); start += IN_ROW) {
            LinearLayout row = new LinearLayout(getContext());
            for (int i = 0; i < IN_ROW; i++) {
                int column = LocaleController.isRTL ? IN_ROW - 1 - i : i;
                int index = start + column;
                // Also in the places that stay empty, so every row has chips of the same width
                View view = index < options.size() ? new Chip(getContext(), options.get(index)) : new View(getContext());
                view.setTag(index);
                row.addView(view, LayoutHelper.createLinear(0, HEIGHT, 1f, i == 0 ? 0 : GAP, 0, 0, 0));
            }
            chipsView.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, HEIGHT, 0, GAP, 0, 0));
        }
    }

    private final class Chip extends TextView {

        private Boolean chosen;

        Chip(Context context, String text) {
            super(context);
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
            setTypeface(AndroidUtilities.bold());
            setGravity(Gravity.CENTER);
            setSingleLine(true);
            setText(text);
            setOnClickListener(v -> onPick.run(text));
        }

        void setChosen(boolean chosen) {
            if (this.chosen != null && this.chosen == chosen) {
                return;
            }
            this.chosen = chosen;
            int accent = Theme.key_featuredStickers_addButton;
            ThemeBind.textColor(this, chosen ? Theme.key_featuredStickers_buttonText : accent, resourcesProvider);
            // The binding only follows the theme from here on, the first color has to be there already
            int color = Theme.getColor(accent, resourcesProvider);
            if (!chosen) {
                color = ColorUtils.blendARGB(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider), color, SOFT);
            }
            ThemeBind.fillBackground(this, Theme.createRoundRectDrawable(dp(RADIUS), color),
                    chosen ? ThemeBind.of(accent) : ThemeBind.blend(Theme.key_windowBackgroundWhite, accent, SOFT), resourcesProvider);
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.RadioButton");
            info.setCheckable(true);
            info.setChecked(Boolean.TRUE.equals(chosen));
        }
    }
}
