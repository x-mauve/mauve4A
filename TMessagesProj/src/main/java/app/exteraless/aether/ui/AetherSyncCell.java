package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.PorterDuff;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;

import app.exteraless.aether.AetherSyncStatus;
import app.exteraless.appearance.AppearanceConfig;
import app.exteraless.appearance.M3CircularProgress;
import app.exteraless.services.ui.ServiceButtonsCell;
import app.exteraless.services.ui.ServiceRowCell;

/** How fresh the deleted messages are. Without a connection the card is taller, with a button. */
final class AetherSyncCell extends ViewGroup {

    private static final int MIN_HEIGHT = 68;
    private static final int SIDE = 21;
    private static final int ICON = 24;
    private static final int TOP = 12;
    /** Between the texts and the button, and under it. */
    private static final int BUTTON_GAP = 14;
    private static final int BUTTON_BOTTOM = 16;
    private static final float SPINNER_STROKE = 2.5f;
    private static final float SOFT = 0.12f;
    private static final int DURATION = 250;

    private final FrameLayout iconLayout;
    private final ImageView iconView;
    private final RadialProgressView spinner;
    private final LinearLayout textLayout;
    private final TextView titleView;
    private final TextView subtitleView;
    private final TextView buttonView;
    private final Theme.ResourcesProvider resourcesProvider;

    private AetherSyncStatus.Kind kind;
    /** How much of the button is there, from 0 to 1. */
    private float expanded;
    private ValueAnimator animator;

    AetherSyncCell(Context context, Theme.ResourcesProvider resourcesProvider, Runnable onSync) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        int side = LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT;

        iconLayout = new FrameLayout(context);
        iconLayout.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        iconView = new ImageView(context);
        iconView.setScaleType(ImageView.ScaleType.CENTER);
        iconLayout.addView(iconView, LayoutHelper.createFrame(ICON, ICON));
        spinner = new RadialProgressView(context, resourcesProvider);
        spinner.setProgressColorKey(Theme.key_featuredStickers_addButton);
        spinner.setStyle(M3CircularProgress.STYLE_CIRCULAR);
        spinner.setStrokeWidth(SPINNER_STROKE);
        spinner.setSize(dp(ICON - SPINNER_STROKE));
        iconLayout.addView(spinner, LayoutHelper.createFrame(ICON, ICON));
        addView(iconLayout);

        textLayout = new LinearLayout(context);
        textLayout.setOrientation(LinearLayout.VERTICAL);
        titleView = createText(context, 16, Theme.key_windowBackgroundWhiteBlackText, side);
        textLayout.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        subtitleView = createText(context, 13, Theme.key_windowBackgroundWhiteGrayText2, side);
        textLayout.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));
        textLayout.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        addView(textLayout);

        buttonView = new TextView(context) {
            @Override
            public CharSequence getAccessibilityClassName() {
                return "android.widget.Button";
            }
        };
        buttonView.setText(getString(R.string.OEAetherTryAgain));
        buttonView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        buttonView.setTypeface(AndroidUtilities.bold());
        buttonView.setGravity(Gravity.CENTER);
        buttonView.setSingleLine(true);
        int accent = Theme.key_featuredStickers_addButton;
        ThemeBind.textColor(buttonView, accent, resourcesProvider);
        int color = ColorUtils.blendARGB(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider), Theme.getColor(accent, resourcesProvider), SOFT);
        ThemeBind.selectorBackground(buttonView,
                Theme.AdaptiveRipple.filledRect(color, ExteraConfig.getPillRadius(ServiceButtonsCell.HEIGHT / 2f)),
                ThemeBind.blend(Theme.key_windowBackgroundWhite, accent, SOFT), ThemeBind.adaptiveRipple(accent), resourcesProvider);
        buttonView.setOnClickListener(v -> onSync.run());
        buttonView.setVisibility(GONE);
        addView(buttonView);

        int radius = dp(AppearanceConfig.sectionRadius());
        setBackground(Theme.createRadSelectorDrawable(0, Theme.getColor(Theme.key_listSelector, resourcesProvider), radius, radius));
        setOnClickListener(v -> onSync.run());
    }

    private TextView createText(Context context, int size, int colorKey, int side) {
        TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        view.setGravity(side);
        ThemeBind.textColor(view, colorKey, resourcesProvider);
        return view;
    }

    /** @param now Unix seconds, by the clock that the status goes by */
    void bind(AetherSyncStatus status, long now, boolean animated) {
        boolean first = kind == null;
        boolean changed = kind != status.kind;
        kind = status.kind;
        titleView.setText(AetherText.syncTitle(status));
        subtitleView.setText(AetherText.syncSubtitle(status, now));
        setContentDescription(titleView.getText() + "\n" + subtitleView.getText());
        if (!changed) {
            return;
        }
        animated &= !first && isAttachedToWindow();
        boolean loading = kind == AetherSyncStatus.Kind.FIRST || kind == AetherSyncStatus.Kind.SYNCING;
        boolean offline = kind == AetherSyncStatus.Kind.OFFLINE;
        if (!loading) {
            iconView.setImageResource(offline ? R.drawable.aether_warning_24 : R.drawable.aether_sync_24);
            ThemeBind.colorFilter(iconView, offline ? Theme.key_text_RedRegular : Theme.key_windowBackgroundWhiteGrayIcon,
                    resourcesProvider, PorterDuff.Mode.SRC_IN);
        }
        AndroidUtilities.updateViewVisibilityAnimated(iconView, !loading, 0.6f, animated);
        AndroidUtilities.updateViewVisibilityAnimated(spinner, loading, 0.6f, animated);
        // The pass that runs answers a tap already
        setClickable(!loading);
        setExpanded(offline, animated);
    }

    private void setExpanded(boolean expand, boolean animated) {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        buttonView.setClickable(expand);
        buttonView.setImportantForAccessibility(expand ? IMPORTANT_FOR_ACCESSIBILITY_YES : IMPORTANT_FOR_ACCESSIBILITY_NO);
        float target = expand ? 1f : 0f;
        if (!animated) {
            applyExpanded(target);
            return;
        }
        animator = ValueAnimator.ofFloat(expanded, target);
        animator.addUpdateListener(animation -> applyExpanded((float) animation.getAnimatedValue()));
        animator.setDuration(DURATION);
        animator.setInterpolator(CubicBezierInterpolator.DEFAULT);
        animator.start();
    }

    private void applyExpanded(float value) {
        expanded = value;
        buttonView.setVisibility(value > 0 ? VISIBLE : GONE);
        buttonView.setAlpha(value);
        requestLayout();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        iconLayout.measure(exactly(dp(ICON)), exactly(dp(ICON)));
        textLayout.measure(exactly(width - dp(ServiceRowCell.TEXT_LEFT_ROOMY + SIDE)), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        buttonView.measure(exactly(width - dp(SIDE * 2)), exactly(dp(ServiceButtonsCell.HEIGHT)));
        int button = dp(BUTTON_GAP + ServiceButtonsCell.HEIGHT + BUTTON_BOTTOM - TOP);
        setMeasuredDimension(width, rowHeight() + Math.round(button * expanded));
    }

    private static int exactly(int size) {
        return MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY);
    }

    private int rowHeight() {
        return Math.max(dp(MIN_HEIGHT), textLayout.getMeasuredHeight() + dp(TOP * 2));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int width = right - left;
        int row = rowHeight();
        boolean rtl = LocaleController.isRTL;
        layout(iconLayout, rtl ? width - dp(SIDE + ICON) : dp(SIDE), (row - dp(ICON)) / 2);
        layout(textLayout, dp(rtl ? SIDE : ServiceRowCell.TEXT_LEFT_ROOMY), (row - textLayout.getMeasuredHeight()) / 2);
        layout(buttonView, dp(SIDE), row - dp(TOP) + dp(BUTTON_GAP));
    }

    private static void layout(View view, int left, int top) {
        view.layout(left, top, left + view.getMeasuredWidth(), top + view.getMeasuredHeight());
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return isClickable() ? "android.widget.Button" : super.getAccessibilityClassName();
    }
}
