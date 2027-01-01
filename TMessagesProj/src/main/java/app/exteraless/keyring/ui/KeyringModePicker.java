package app.exteraless.keyring.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;

import java.util.HashSet;

import app.exteraless.keyring.KeyringMode;

/** What happens when Aether asks for the phrase: a title, what the choice means, and three parts in one line. */
final class KeyringModePicker extends LinearLayout implements Theme.Colorable {

    private static final int HEIGHT = 44;

    private final Theme.ResourcesProvider resourcesProvider;
    private final TextView titleView;
    private final TextView infoView;
    private final Parts parts;
    private KeyringMode mode;
    private boolean paused;
    private Utilities.Callback<KeyringMode> onPick;

    KeyringModePicker(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setOrientation(VERTICAL);
        setPadding(dp(18), dp(14), dp(18), dp(16));
        int side = LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT;

        titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        titleView.setGravity(side);
        titleView.setText(getString(R.string.OEKeyringMode));
        addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        infoView = new TextView(context);
        infoView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        infoView.setGravity(side);
        addView(infoView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

        parts = new Parts(context);
        parts.add(KeyringMode.AUTOMATIC, getString(R.string.OEKeyringAuto));
        parts.add(KeyringMode.ASK, getString(R.string.OEKeyringAsk));
        parts.add(KeyringMode.OFF, getString(R.string.OEKeyringOff));
        addView(parts, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 0));
        updateColors();
    }

    void setOnPick(Utilities.Callback<KeyringMode> onPick) {
        this.onPick = onPick;
    }

    void set(KeyringMode mode, boolean paused, boolean animated) {
        animated &= SharedConfig.animationsEnabled();
        this.mode = mode;
        this.paused = paused;
        String info = getString(paused ? R.string.OEKeyringModePaused
                : mode == KeyringMode.AUTOMATIC ? R.string.OEKeyringAutoInfo
                : mode == KeyringMode.ASK ? R.string.OEKeyringAskInfo : R.string.OEKeyringOffInfo);
        if (animated && !info.contentEquals(infoView.getText())) {
            infoView.animate().cancel();
            infoView.setAlpha(0f);
            infoView.animate().alpha(1f).setDuration(200).setInterpolator(CubicBezierInterpolator.EASE_OUT).start();
        }
        infoView.setText(info);
        parts.setAlpha(paused ? 0.6f : 1f);
        for (int i = 0; i < parts.getChildCount(); i++) {
            Part part = (Part) parts.getChildAt(i);
            part.setChosen(part.mode == mode, animated);
            part.setEnabled(!paused);
        }
    }

    @Override
    public void updateColors() {
        titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
        infoView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider));
        for (int i = 0; i < parts.getChildCount(); i++) {
            ((Part) parts.getChildAt(i)).updateColors();
        }
    }

    @Override
    public void addColorKeys(HashSet<Integer> colors) {
        colors.add(Theme.key_windowBackgroundWhiteBlackText);
        colors.add(Theme.key_windowBackgroundWhiteGrayText2);
        colors.add(Theme.key_windowBackgroundWhite);
        colors.add(Theme.key_featuredStickers_addButton);
        colors.add(Theme.key_featuredStickers_buttonText);
    }

    /** Lays the parts out in one line, and gives up on the larger text and then on the uneven widths to fit the labels. */
    private final class Parts extends ViewGroup {

        private final float[] weights = {1.25f, 1f, 0.8f};
        private final int[] widths = new int[3];

        Parts(Context context) {
            super(context);
        }

        void add(KeyringMode mode, CharSequence label) {
            Part part = new Part(getContext(), mode);
            part.setText(label);
            part.setOnClickListener(v -> {
                if (paused || KeyringModePicker.this.mode == mode) {
                    return;
                }
                set(mode, false, true);
                if (onPick != null) {
                    onPick.run(mode);
                }
            });
            addView(part);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            int available = width - dp(2) * (getChildCount() - 1);
            if (!fits(available, 15, false) && !fits(available, 13, false)) {
                fits(available, 13, true);
            }
            for (int i = 0; i < getChildCount(); i++) {
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(widths[i], MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(dp(HEIGHT), MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(width, dp(HEIGHT));
        }

        private boolean fits(int available, int textSize, boolean equal) {
            float total = 0;
            for (int i = 0; i < getChildCount(); i++) {
                total += equal ? 1 : weights[i];
            }
            boolean fits = true;
            int used = 0;
            for (int i = 0; i < getChildCount(); i++) {
                Part part = (Part) getChildAt(i);
                part.setTextSize(TypedValue.COMPLEX_UNIT_DIP, textSize);
                // The last one takes what rounding has left
                widths[i] = i == getChildCount() - 1 ? available - used : (int) (available * (equal ? 1 : weights[i]) / total);
                used += widths[i];
                fits &= part.getPaint().measureText(part.getText().toString()) + dp(8) <= widths[i];
            }
            return fits;
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            int x = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                int childWidth = child.getMeasuredWidth();
                int childLeft = LocaleController.isRTL ? right - left - x - childWidth : x;
                child.layout(childLeft, 0, childLeft + childWidth, child.getMeasuredHeight());
                x += childWidth + dp(2);
            }
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setCollectionInfo(AccessibilityNodeInfo.CollectionInfo.obtain(1, getChildCount(), false,
                    AccessibilityNodeInfo.CollectionInfo.SELECTION_MODE_SINGLE));
        }
    }

    private final class Part extends TextView {

        final KeyringMode mode;
        private boolean chosen;
        private final AnimatedFloat progress = new AnimatedFloat(this, 200, CubicBezierInterpolator.EASE_OUT);
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();
        private final float[] radii = new float[8];

        Part(Context context, KeyringMode mode) {
            super(context);
            this.mode = mode;
            setGravity(Gravity.CENTER);
            setTypeface(AndroidUtilities.bold());
            // Not setSingleLine: a centered line that scrolls sideways moves the canvas under the background
            setMaxLines(1);
        }

        void setChosen(boolean chosen, boolean animated) {
            this.chosen = chosen;
            if (!animated) {
                progress.set(chosen ? 1 : 0, true);
            }
            updateColors();
        }

        void updateColors() {
            int first = mode.ordinal() == 0 ? outer() : inner();
            int last = mode.ordinal() == KeyringMode.values().length - 1 ? outer() : inner();
            if (chosen) {
                first = last = outer();
            }
            int left = LocaleController.isRTL ? last : first;
            int right = LocaleController.isRTL ? first : last;
            setForeground(Theme.createRadSelectorDrawable(
                    Theme.getColor(Theme.key_listSelector, resourcesProvider), left, right, right, left));
            invalidate();
        }

        private int outer() {
            return (int) ExteraConfig.getPillRadius(HEIGHT / 2f);
        }

        private int inner() {
            return Math.min(6, outer());
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float t = progress.set(chosen ? 1 : 0);
            int accent = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider);
            int card = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
            paint.setColor(KeyringColors.blend(KeyringColors.soft(card, accent), accent, t));
            int text = KeyringColors.blend(accent, Theme.getColor(Theme.key_featuredStickers_buttonText, resourcesProvider), t);
            // Setting the same color again would redraw the view forever
            if (getCurrentTextColor() != text) {
                setTextColor(text);
            }

            float outer = dp(outer());
            float inner = dp(inner());
            boolean rtl = LocaleController.isRTL;
            boolean start = mode.ordinal() == 0;
            boolean end = mode.ordinal() == KeyringMode.values().length - 1;
            float left = rtl ? (end ? outer : inner) : (start ? outer : inner);
            float right = rtl ? (start ? outer : inner) : (end ? outer : inner);
            left = AndroidUtilities.lerp(left, outer, t);
            right = AndroidUtilities.lerp(right, outer, t);
            radii[0] = radii[1] = radii[6] = radii[7] = left;
            radii[2] = radii[3] = radii[4] = radii[5] = right;
            rect.set(0, 0, getWidth(), getHeight());
            path.rewind();
            path.addRoundRect(rect, radii, Path.Direction.CW);
            canvas.drawPath(path, paint);
            super.onDraw(canvas);
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.RadioButton");
            info.setCheckable(true);
            info.setChecked(chosen);
            info.setSelected(chosen);
            info.setCollectionItemInfo(AccessibilityNodeInfo.CollectionItemInfo.obtain(0, 1, mode.ordinal(), 1, false, chosen));
        }
    }
}
