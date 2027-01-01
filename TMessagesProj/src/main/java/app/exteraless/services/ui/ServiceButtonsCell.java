package app.exteraless.services.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.CircularProgressDrawable;
import org.telegram.ui.Components.ColoredImageSpan;

import java.util.HashSet;

/** One or two buttons under the card, side by side while their labels fit. */
public final class ServiceButtonsCell extends ViewGroup implements Theme.Colorable {

    public static final int HEIGHT = 48;
    public static final int GAP = 10;

    private final Theme.ResourcesProvider resourcesProvider;
    private final PrimaryButton primary;
    private final TextView secondary;
    private boolean stacked;
    private boolean primaryFilled = true;
    private boolean secondaryFilled;

    public ServiceButtonsCell(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setPadding(dp(18), dp(14), dp(18), dp(14));
        primary = new PrimaryButton(context);
        setUpButton(primary);
        secondary = createButton(context);
        for (TextView button : new TextView[]{primary, secondary}) {
            button.setVisibility(GONE);
            addView(button);
        }
        updateColors();
    }

    public static TextView createButton(Context context) {
        TextView button = new TextView(context);
        setUpButton(button);
        return button;
    }

    /** The main button of a screen, outside of this cell. */
    public static TextView createMainButton(Context context, Theme.ResourcesProvider resourcesProvider) {
        return createPill(context, Theme.key_featuredStickers_buttonText, Theme.key_featuredStickers_addButton, resourcesProvider);
    }

    /** The second button of a screen, in the color of the sections. */
    public static TextView createCardButton(Context context, Theme.ResourcesProvider resourcesProvider) {
        return createPill(context, Theme.key_featuredStickers_addButton, Theme.key_windowBackgroundWhite, resourcesProvider);
    }

    private static TextView createPill(Context context, int textKey, int backgroundKey, Theme.ResourcesProvider resourcesProvider) {
        TextView button = new TextView(context) {
            @Override
            public CharSequence getAccessibilityClassName() {
                return "android.widget.Button";
            }
        };
        button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        button.setTypeface(AndroidUtilities.bold());
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(true);
        button.setEllipsize(TextUtils.TruncateAt.END);
        button.setPadding(dp(20), 0, dp(20), 0);
        ThemeBind.textColor(button, textKey, resourcesProvider);
        ThemeBind.selectorBackground(button,
                Theme.AdaptiveRipple.filledRect(Theme.getColor(backgroundKey, resourcesProvider), ExteraConfig.getPillRadius(HEIGHT / 2f)),
                ThemeBind.of(backgroundKey), ThemeBind.adaptiveRipple(backgroundKey), resourcesProvider);
        return button;
    }

    private static void setUpButton(TextView button) {
        button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        button.setTypeface(AndroidUtilities.bold());
        button.setGravity(Gravity.CENTER);
        // Not setSingleLine: the labels are measured without a limit first, and a centered line would stay scrolled away
        button.setMaxLines(1);
        button.setEllipsize(TextUtils.TruncateAt.END);
        button.setPadding(dp(12), 0, dp(12), 0);
    }

    /** @param icon 0 for none; a null text hides the button */
    public void setPrimary(CharSequence text, int icon, Runnable onClick) {
        setButton(primary, text, icon, onClick);
    }

    public void setSecondary(CharSequence text, int icon, Runnable onClick) {
        setButton(secondary, text, icon, onClick);
    }

    private static void setButton(TextView button, CharSequence text, int icon, Runnable onClick) {
        button.setVisibility(text != null ? VISIBLE : GONE);
        if (text == null) {
            button.setOnClickListener(null);
            return;
        }
        if (icon != 0) {
            SpannableStringBuilder label = new SpannableStringBuilder("i  ").append(text);
            ColoredImageSpan span = new ColoredImageSpan(icon, ColoredImageSpan.ALIGN_CENTER);
            span.setSize(dp(20));
            label.setSpan(span, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            button.setText(label);
        } else {
            button.setText(text);
        }
        button.setContentDescription(text);
        button.setOnClickListener(v -> onClick.run());
    }

    /** Which buttons stand out. The main one does unless said otherwise. */
    public void setFilled(boolean primaryFilled, boolean secondaryFilled) {
        this.primaryFilled = primaryFilled;
        this.secondaryFilled = secondaryFilled;
        updateColors();
    }

    public void setEnabled(boolean primaryEnabled, boolean secondaryEnabled) {
        setEnabled(primary, primaryEnabled);
        setEnabled(secondary, secondaryEnabled);
    }

    /** Shows a spinner instead of the label of the main button, which can't be tapped meanwhile. Call after {@link #setEnabled}. */
    public void setLoading(boolean loading) {
        primary.setLoading(loading);
        if (loading) {
            primary.setEnabled(false);
            primary.setAlpha(1f);
        }
    }

    public static void setEnabled(View button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.5f);
    }

    @Override
    public void updateColors() {
        setColors(primary, primaryFilled);
        setColors(secondary, secondaryFilled);
    }

    private void setColors(TextView button, boolean filled) {
        if (!filled) {
            setSoftColors(button, resourcesProvider);
            return;
        }
        button.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText, resourcesProvider));
        button.setBackground(Theme.AdaptiveRipple.filledRect(Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider),
                ExteraConfig.getPillRadius(HEIGHT / 2f)));
    }

    /** The look of a button that isn't the main one. */
    public static void setSoftColors(TextView button, Theme.ResourcesProvider resourcesProvider) {
        int accent = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider);
        int soft = ColorUtils.blendARGB(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider), accent, 0.12f);
        button.setTextColor(accent);
        button.setBackground(Theme.AdaptiveRipple.filledRect(soft, ExteraConfig.getPillRadius(HEIGHT / 2f)));
    }

    @Override
    public void addColorKeys(HashSet<Integer> colors) {
        colors.add(Theme.key_featuredStickers_addButton);
        colors.add(Theme.key_featuredStickers_buttonText);
        colors.add(Theme.key_windowBackgroundWhite);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int available = width - getPaddingLeft() - getPaddingRight();
        int column = (available - dp(GAP)) / 2;
        boolean both = primary.getVisibility() == VISIBLE && secondary.getVisibility() == VISIBLE;
        stacked = both && Math.max(labelWidth(primary), labelWidth(secondary)) > column;
        int buttonWidth = MeasureSpec.makeMeasureSpec(both && !stacked ? column : available, MeasureSpec.EXACTLY);
        int buttonHeight = MeasureSpec.makeMeasureSpec(dp(HEIGHT), MeasureSpec.EXACTLY);
        primary.measure(buttonWidth, buttonHeight);
        secondary.measure(buttonWidth, buttonHeight);
        int rows = stacked ? 2 : 1;
        setMeasuredDimension(width, getPaddingTop() + getPaddingBottom() + dp(HEIGHT) * rows + dp(GAP) * (rows - 1));
    }

    private static int labelWidth(TextView button) {
        int unlimited = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        button.measure(unlimited, unlimited);
        return button.getMeasuredWidth();
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int x = getPaddingLeft();
        int y = getPaddingTop();
        TextView first = LocaleController.isRTL && !stacked ? secondary : primary;
        for (TextView button : new TextView[]{first, first == primary ? secondary : primary}) {
            if (button.getVisibility() == GONE) {
                continue;
            }
            button.layout(x, y, x + button.getMeasuredWidth(), y + button.getMeasuredHeight());
            if (stacked) {
                y += button.getMeasuredHeight() + dp(GAP);
            } else {
                x += button.getMeasuredWidth() + dp(GAP);
            }
        }
    }

    private static final class PrimaryButton extends TextView {

        private CircularProgressDrawable progress;

        PrimaryButton(Context context) {
            super(context);
        }

        void setLoading(boolean loading) {
            if (loading == (progress != null)) {
                return;
            }
            if (loading) {
                progress = new CircularProgressDrawable(getCurrentTextColor());
                progress.setCallback(this);
            } else {
                progress.setCallback(null);
                progress.setVisible(false, false);
                progress = null;
            }
            invalidate();
        }

        @Override
        protected boolean verifyDrawable(Drawable who) {
            return who == progress || super.verifyDrawable(who);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (progress != null) {
                progress.setBounds(0, 0, getWidth(), getHeight());
                progress.draw(canvas);
            } else {
                super.onDraw(canvas);
            }
        }
    }
}
