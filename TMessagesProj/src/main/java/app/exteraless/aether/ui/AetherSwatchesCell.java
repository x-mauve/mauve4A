package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.SweepGradient;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;

import app.exteraless.aether.AetherMark;

/** The color of the mark: three from the theme and one of the person's own. */
final class AetherSwatchesCell extends LinearLayout {

    private static final int HEIGHT = 56;
    private static final int SWATCH = 44;
    private static final int CIRCLE = 28;
    /** Around the chosen circle, with a gap of the same width. */
    private static final int RING = 2;

    private final Theme.ResourcesProvider resourcesProvider;
    private final Swatch[] swatches;
    private boolean divider;

    /** @param onPick gets a choice of {@link AetherMark}. The own color is still to be asked for */
    AetherSwatchesCell(Context context, Theme.ResourcesProvider resourcesProvider, Utilities.Callback<Integer> onPick) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setWillNotDraw(false);
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(dp(HEIGHT));
        boolean rtl = LocaleController.isRTL;
        TextView titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        titleView.setGravity(rtl ? Gravity.RIGHT : Gravity.LEFT);
        titleView.setText(getString(R.string.OEAetherMarkColor));
        ThemeBind.textColor(titleView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        swatches = new Swatch[]{
                new Swatch(context, AetherMark.ACCENT, Theme.key_featuredStickers_addButton, R.string.OEAetherMarkAccent),
                new Swatch(context, AetherMark.RED, Theme.key_text_RedRegular, R.string.OEAetherMarkRed),
                new Swatch(context, AetherMark.GRAY, Theme.key_windowBackgroundWhiteGrayText2, R.string.OEAetherMarkGray),
                new Swatch(context, AetherMark.OWN, -1, R.string.OEAetherMarkOwn)
        };
        LayoutParams titleParams = LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, rtl ? 8 : 21, 8, rtl ? 21 : 8, 8);
        setPadding(dp(rtl ? 10 : 0), 0, dp(rtl ? 0 : 10), 0);
        if (!rtl) {
            addView(titleView, titleParams);
        }
        for (int i = 0; i < swatches.length; i++) {
            Swatch swatch = swatches[rtl ? swatches.length - 1 - i : i];
            swatch.setOnClickListener(v -> onPick.run(swatch.choice));
            addView(swatch, LayoutHelper.createLinear(SWATCH, SWATCH));
        }
        if (rtl) {
            addView(titleView, titleParams);
        }
    }

    void bind(boolean divider) {
        this.divider = divider;
        for (Swatch swatch : swatches) {
            swatch.invalidate();
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (divider) {
            int y = getHeight() - 1;
            boolean rtl = LocaleController.isRTL;
            canvas.drawLine(rtl ? 0 : dp(21), y, getWidth() - (rtl ? dp(21) : 0), y, Theme.dividerPaint);
        }
    }

    private final class Swatch extends View {

        final int choice;
        private final int colorKey;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private SweepGradient wheel;

        /** @param colorKey -1 for the own color */
        Swatch(Context context, int choice, int colorKey, int name) {
            super(context);
            this.choice = choice;
            this.colorKey = colorKey;
            setContentDescription(getString(name));
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(dp(RING));
            setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, resourcesProvider), Theme.RIPPLE_MASK_CIRCLE_20DP, dp(SWATCH / 2)));
        }

        private boolean isChosen() {
            return AetherMark.choice() == choice;
        }

        // Read at every drawing, so a change of the theme needs no binding of its own
        @Override
        protected void onDraw(Canvas canvas) {
            float x = getWidth() / 2f;
            float y = getHeight() / 2f;
            float radius = dp(CIRCLE) / 2f;
            int color = colorKey >= 0 ? Theme.getColor(colorKey, resourcesProvider) : AetherMark.own();
            if (color != 0) {
                paint.setShader(null);
                paint.setColor(color);
            } else {
                if (wheel == null) {
                    wheel = new SweepGradient(x, y, new int[]{Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED}, null);
                }
                paint.setColor(Color.BLACK);
                paint.setShader(wheel);
            }
            canvas.drawCircle(x, y, radius, paint);
            if (isChosen()) {
                ringPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
                canvas.drawCircle(x, y, radius + dp(RING) * 1.5f, ringPaint);
            }
        }

        @Override
        protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            wheel = null;
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.RadioButton");
            info.setCheckable(true);
            info.setChecked(isChosen());
        }
    }
}
