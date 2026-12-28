package app.exteraless.accountswitcher;

import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import org.telegram.ui.ActionBar.Theme;

/**
 * A column of dots, one per account, with a pill on the current one. The pill stretches from a dot to the
 * next one as in Material 3: first one edge moves over, then the other follows.
 */
public final class SwitcherDots {

    private static final float DOT_DP = 4;
    private static final float SPACING_DP = 7;
    private static final float PILL_DP = 8;

    private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF rect = new RectF();

    private SwitcherDots() {
    }

    public static void draw(Canvas canvas, float cx, float cy, float position, int count,
                            float strength, int activeColor, int idleColor) {
        if (count <= 0) {
            return;
        }
        final int inView = SwitcherPosition.dotsInView(count);
        final float windowStart = SwitcherPosition.windowStart(position, count);
        final float spacing = dpf2(SPACING_DP);
        final float radius = dpf2(DOT_DP) / 2f;
        final float top = cy - (inView - 1) / 2f * spacing;

        final float within = Math.max(0, Math.min(count - 1, position));
        final int from = (int) within;
        final float fraction = within - from;

        paint.setColor(Theme.multAlpha(idleColor, strength));
        for (int i = 0; i < count; i++) {
            final float slot = i - windowStart;
            // dots entering or leaving the window grow and shrink
            final float scale = Math.min(1, Math.min(slot + 1, inView - slot));
            // the pill stands in for the current dot
            final float covered = i == from ? 1 - Math.min(1, fraction * 2)
                    : i == from + 1 ? Math.max(0, fraction * 2 - 1) : 0;
            if (scale <= 0 || covered >= 1) {
                continue;
            }
            canvas.drawCircle(cx, top + slot * spacing, radius * scale, paint);
        }

        final float origin = top + (from - windowStart) * spacing;
        // past the ends the whole pill gives a little
        final float overshoot = (position - within) * spacing;
        final float upper = origin + Math.max(0, fraction * 2 - 1) * spacing + overshoot;
        final float lower = origin + Math.min(1, fraction * 2) * spacing + overshoot;
        final float half = dpf2(PILL_DP) / 2f;
        rect.set(cx - radius, upper - half, cx + radius, lower + half);
        paint.setColor(Theme.multAlpha(activeColor, strength));
        canvas.drawRoundRect(rect, radius, radius, paint);
    }
}
