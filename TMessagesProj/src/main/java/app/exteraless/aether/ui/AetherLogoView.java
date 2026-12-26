package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.core.content.ContextCompat;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.RadialProgressView;

import java.util.HashSet;

import app.exteraless.appearance.M3CircularProgress;

/** The logo with an optional badge in its corner or a turning ring around it. */
final class AetherLogoView extends View implements Theme.Colorable {

    static final int LOGO = 96;
    /** Room on every side for the badge and the ring, so that neither is cut off while the view fades. */
    static final int MARGIN = 12;
    static final int SIZE = LOGO + 2 * MARGIN;

    private static final int BADGE = 36;
    private static final int BADGE_ICON = 20;
    /** How far the badge sticks out of the logo. */
    private static final int BADGE_OFFSET = 4;
    private static final int BADGE_RING = 5;
    private static final int LOADING_STROKE = 5;

    private final Theme.ResourcesProvider resourcesProvider;
    private final Drawable logo;
    private final RadialProgressView progress;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Drawable badge;
    private boolean redBadge;
    private boolean loading;

    AetherLogoView(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        logo = ContextCompat.getDrawable(context, R.drawable.aether_logo);
        // Only draws, it is never in the view tree
        progress = new RadialProgressView(context, resourcesProvider);
        progress.setProgressColorKey(Theme.key_featuredStickers_addButton);
        progress.setStyle(M3CircularProgress.STYLE_CIRCULAR);
        progress.setStrokeWidth(LOADING_STROKE);
        progress.setSize(dp(SIZE - LOADING_STROKE));
    }

    /** @param icon 0 for none */
    void setBadge(int icon, boolean red) {
        badge = icon != 0 ? ContextCompat.getDrawable(getContext(), icon).mutate() : null;
        redBadge = red;
        updateColors();
    }

    void setLoading(boolean loading) {
        this.loading = loading;
        invalidate();
    }

    @Override
    public void updateColors() {
        if (badge != null) {
            badge.setColorFilter(new PorterDuffColorFilter(
                    Theme.getColor(Theme.key_featuredStickers_buttonText, resourcesProvider), PorterDuff.Mode.SRC_IN));
        }
        progress.updateColors();
        invalidate();
    }

    @Override
    public void addColorKeys(HashSet<Integer> colors) {
        colors.add(Theme.key_featuredStickers_addButton);
        colors.add(Theme.key_featuredStickers_buttonText);
        colors.add(Theme.key_text_RedRegular);
        colors.add(Theme.key_windowBackgroundGray);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(dp(SIZE), dp(SIZE));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int margin = dp(MARGIN);
        logo.setBounds(margin, margin, margin + dp(LOGO), margin + dp(LOGO));
        logo.draw(canvas);
        if (badge != null) {
            float center = dpf2(MARGIN + LOGO + BADGE_OFFSET - BADGE / 2f);
            paint.setColor(Theme.getColor(Theme.key_windowBackgroundGray, resourcesProvider));
            canvas.drawCircle(center, center, dpf2(BADGE / 2f + BADGE_RING), paint);
            paint.setColor(Theme.getColor(redBadge ? Theme.key_text_RedRegular : Theme.key_featuredStickers_addButton, resourcesProvider));
            canvas.drawCircle(center, center, dpf2(BADGE / 2f), paint);
            int left = Math.round(center - dpf2(BADGE_ICON / 2f));
            badge.setBounds(left, left, left + dp(BADGE_ICON), left + dp(BADGE_ICON));
            badge.draw(canvas);
        }
        if (loading) {
            progress.draw(canvas, getWidth() / 2f, getHeight() / 2f);
            invalidate();
        }
    }
}
