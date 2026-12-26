package app.exteraless.aether.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.CubicBezierInterpolator;

import java.util.HashSet;

/** How much of a limit is used. The numbers next to it say the same, so a screen reader skips it. */
final class AetherBarView extends View implements Theme.Colorable {

    static final int BIG_HEIGHT = 28;
    static final int SMALL_HEIGHT = 6;

    private static final int DURATION = 200;
    private static final int LINE = 4;

    private final Theme.ResourcesProvider resourcesProvider;
    private final boolean big;
    private final int thickness;
    private final int gap;
    private final int outerRadius;
    private final int innerRadius;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();
    private final AnimatedFloat animatedPart = new AnimatedFloat(this, DURATION, CubicBezierInterpolator.DEFAULT);
    private float part;

    /** @param big the one in the header, with a line between its two parts */
    AetherBarView(Context context, Theme.ResourcesProvider resourcesProvider, boolean big) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.big = big;
        thickness = dp(big ? 12 : SMALL_HEIGHT);
        gap = dp(big ? 5 : 4);
        outerRadius = dp(big ? 6 : 3);
        innerRadius = dp(big ? 2 : 3);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** @param part from 0 to 1 */
    void setPart(float part, boolean animated) {
        this.part = part;
        if (!animated) {
            animatedPart.set(part, true);
        }
        invalidate();
    }

    @Override
    public void updateColors() {
        invalidate();
    }

    @Override
    public void addColorKeys(HashSet<Integer> colors) {
        colors.add(Theme.key_featuredStickers_addButton);
        colors.add(Theme.key_windowBackgroundWhite);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(big ? BIG_HEIGHT : SMALL_HEIGHT));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float width = getWidth();
        float shown = animatedPart.set(part);
        int accent = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider);
        int empty = ColorUtils.blendARGB(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider), accent, big ? 0.22f : 0.12f);
        if (LocaleController.isRTL) {
            canvas.scale(-1, 1, width / 2, 0);
        }
        if (shown <= 0 || shown >= 1) {
            drawPiece(canvas, 0, width, outerRadius, outerRadius, shown <= 0 ? empty : accent);
            return;
        }
        float between = big ? 2 * gap + dp(LINE) : gap;
        // Neither end may shrink to a sliver
        float end = Math.max(outerRadius, Math.min(width - between - outerRadius, width * shown));
        drawPiece(canvas, 0, end, outerRadius, innerRadius, accent);
        if (big) {
            rect.set(end + gap, 0, end + gap + dp(LINE), getHeight());
            canvas.drawRoundRect(rect, dp(LINE) / 2f, dp(LINE) / 2f, paint);
        }
        drawPiece(canvas, end + between, width, innerRadius, outerRadius, empty);
    }

    private void drawPiece(Canvas canvas, float left, float right, float leftRadius, float rightRadius, int color) {
        paint.setColor(color);
        float top = (getHeight() - thickness) / 2f;
        rect.set(left, top, right, top + thickness);
        path.rewind();
        path.addRoundRect(rect, new float[]{leftRadius, leftRadius, rightRadius, rightRadius, rightRadius, rightRadius, leftRadius, leftRadius},
                Path.Direction.CW);
        canvas.drawPath(path, paint);
    }
}
