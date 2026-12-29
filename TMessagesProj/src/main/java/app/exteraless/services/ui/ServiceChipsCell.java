package app.exteraless.services.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;

import java.util.HashSet;

/** Labels that only tell something, as many in a line as fit. */
public final class ServiceChipsCell extends ViewGroup implements Theme.Colorable {

    private static final int HEIGHT = 36;
    private static final int GAP = 8;

    private final Theme.ResourcesProvider resourcesProvider;

    public ServiceChipsCell(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setPadding(dp(18), dp(16), dp(18), dp(16));
    }

    public void addChip(int icon, CharSequence text) {
        boolean rtl = LocaleController.isRTL;
        TextView chip = new TextView(getContext());
        chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setSingleLine(true);
        chip.setEllipsize(TextUtils.TruncateAt.END);
        chip.setText(text);
        chip.setPadding(dp(rtl ? 12 : 10), 0, dp(rtl ? 10 : 12), 0);
        Drawable drawable = ContextCompat.getDrawable(getContext(), icon).mutate();
        drawable.setBounds(0, 0, dp(18), dp(18));
        chip.setCompoundDrawables(rtl ? null : drawable, null, rtl ? drawable : null, null);
        chip.setCompoundDrawablePadding(dp(7));
        addView(chip);
        updateColors();
    }

    @Override
    public void updateColors() {
        int background = Theme.getColor(Theme.key_windowBackgroundGray, resourcesProvider);
        int text = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider);
        for (int i = 0; i < getChildCount(); i++) {
            TextView chip = (TextView) getChildAt(i);
            chip.setTextColor(text);
            chip.setBackground(Theme.createRoundRectDrawable(dp(ExteraConfig.getPillRadius(HEIGHT / 2f)), background));
            for (Drawable drawable : chip.getCompoundDrawables()) {
                if (drawable != null) {
                    drawable.setColorFilter(new PorterDuffColorFilter(text, PorterDuff.Mode.SRC_IN));
                }
            }
        }
    }

    @Override
    public void addColorKeys(HashSet<Integer> colors) {
        colors.add(Theme.key_windowBackgroundGray);
        colors.add(Theme.key_windowBackgroundWhiteGrayText2);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int chipWidth = MeasureSpec.makeMeasureSpec(width - getPaddingLeft() - getPaddingRight(), MeasureSpec.AT_MOST);
        int chipHeight = MeasureSpec.makeMeasureSpec(dp(HEIGHT), MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(chipWidth, chipHeight);
        }
        setMeasuredDimension(width, place(width, false));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        place(right - left, true);
    }

    /** Goes through the lines and returns the height they take. */
    private int place(int width, boolean layout) {
        int start = getPaddingLeft();
        int end = width - getPaddingRight();
        int x = start;
        int y = getPaddingTop();
        for (int i = 0; i < getChildCount(); i++) {
            View chip = getChildAt(i);
            int chipWidth = chip.getMeasuredWidth();
            if (x > start && x + chipWidth > end) {
                x = start;
                y += dp(HEIGHT + GAP);
            }
            if (layout) {
                int chipLeft = LocaleController.isRTL ? width - x - chipWidth : x;
                chip.layout(chipLeft, y, chipLeft + chipWidth, y + chip.getMeasuredHeight());
            }
            x += chipWidth + dp(GAP);
        }
        return y + dp(HEIGHT) + getPaddingBottom();
    }
}
