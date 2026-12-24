package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

import java.util.HashSet;
import java.util.Objects;

import app.exteraless.aether.AetherLimits;

/** A limit: what it is, how much of it is used, and a bar when there is a ceiling to fill. */
final class AetherLimitCell extends LinearLayout implements Theme.Colorable {

    /** In line with the rows without an icon. */
    private static final int SIDE = 21;
    private static final int ID_BIT = 1 << 29;

    private final Theme.ResourcesProvider resourcesProvider;
    private final TextView titleView;
    private final TextView valueView;
    private final AetherBarView barView;
    private AetherLimits.Row row;
    private boolean divider;

    AetherLimitCell(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setWillNotDraw(false);
        setOrientation(VERTICAL);
        titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        titleView.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        ThemeBind.textColor(titleView, Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        valueView = new TextView(context);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        valueView.setSingleLine(true);
        ThemeBind.textColor(valueView, Theme.key_windowBackgroundWhiteGrayText2, resourcesProvider);
        addView(line(context, titleView, valueView), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, SIDE, 0, SIDE, 0));
        barView = new AetherBarView(context, resourcesProvider, false);
        addView(barView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, AetherBarView.SMALL_HEIGHT, SIDE, 12, SIDE, 0));
    }

    /** A text and its value at the opposite end. */
    static LinearLayout line(Context context, TextView text, TextView value) {
        boolean rtl = LocaleController.isRTL;
        LinearLayout line = new LinearLayout(context);
        LayoutParams textParams = LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f);
        LayoutParams valueParams = LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, rtl ? 0 : 12, 0, rtl ? 12 : 0, 0);
        line.addView(rtl ? value : text, rtl ? valueParams : textParams);
        line.addView(rtl ? text : value, rtl ? textParams : valueParams);
        return line;
    }

    private void bind(CharSequence title, AetherLimits.Row row, boolean divider) {
        // The bar slides to new numbers, but not from another limit
        boolean animated = this.row != null && this.row.key.equals(row.key);
        this.row = row;
        this.divider = divider;
        titleView.setText(title);
        boolean bar = row.isCounted() && !row.isUnlimited();
        barView.setVisibility(bar ? VISIBLE : GONE);
        barView.setPart(row.part(), animated);
        setPadding(0, dp(14), 0, dp(bar ? 16 : 14));
        updateColors();
        invalidate();
    }

    @Override
    public void updateColors() {
        if (row != null) {
            valueView.setText(AetherText.value(row, false, resourcesProvider));
        }
    }

    @Override
    public void addColorKeys(HashSet<Integer> colors) {
        colors.add(Theme.key_windowBackgroundWhiteValueText);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // The list lets a row be as narrow as its text, and without a bar nothing else fills it
        super.onMeasure(MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY), heightMeasureSpec);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (divider) {
            int y = getHeight() - 1;
            boolean rtl = LocaleController.isRTL;
            canvas.drawLine(rtl ? 0 : dp(SIDE), y, getWidth() - (rtl ? dp(SIDE) : 0), y, Theme.dividerPaint);
        }
    }

    static final class Factory extends UItem.UItemFactory<AetherLimitCell> {

        static {
            setup(new Factory());
        }

        static UItem of(String title, AetherLimits.Row row) {
            UItem item = UItem.ofFactory(Factory.class);
            item.id = ID_BIT | row.key.hashCode() & ID_BIT - 1;
            item.text = title;
            item.object = row;
            return item;
        }

        @Override
        public AetherLimitCell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            return new AetherLimitCell(context, resourcesProvider);
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            ((AetherLimitCell) view).bind(item.text, (AetherLimits.Row) item.object, divider);
        }

        @Override
        public boolean isClickable() {
            return false;
        }

        @Override
        public boolean equals(UItem a, UItem b) {
            return a.id == b.id;
        }

        @Override
        public boolean contentsEquals(UItem a, UItem b) {
            AetherLimits.Row first = (AetherLimits.Row) a.object;
            AetherLimits.Row second = (AetherLimits.Row) b.object;
            return TextUtils.equals(a.text, b.text) && first.limit == second.limit && Objects.equals(first.used, second.used);
        }
    }
}
