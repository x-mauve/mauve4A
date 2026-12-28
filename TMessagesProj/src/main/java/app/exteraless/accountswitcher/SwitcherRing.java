package app.exteraless.accountswitcher;

import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;

/** The gradient ring around the avatar. Keep one per account, so that its shader is built once. */
public final class SwitcherRing {

    private static final int TOP_COLOR = 0xFF5BC8E8;
    private static final int BOTTOM_COLOR = 0xFFE0AC3C;
    private static final float STROKE_DP = 2;
    private static final float GAP_DP = 2;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int color;
    private float size;

    public SwitcherRing() {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dpf2(STROKE_DP));
    }

    /** How far the ring reaches from the center, around an avatar of the given radius. */
    public static float outerRadius(float avatarRadius) {
        return avatarRadius + dpf2(GAP_DP + STROKE_DP);
    }

    public void draw(Canvas canvas, float cx, float cy, float radius, int accountColor) {
        draw(canvas, cx, cy, radius, accountColor, 1f);
    }

    public void draw(Canvas canvas, float cx, float cy, float radius, int accountColor, float alpha) {
        final float ring = radius + dpf2(GAP_DP + STROKE_DP / 2f);
        if (color != accountColor || size != ring) {
            color = accountColor;
            size = ring;
            // from the top left point of the circle to the bottom right one
            final float end = ring * 0.707f;
            paint.setShader(new LinearGradient(-end, -end, end, end,
                    new int[]{TOP_COLOR, accountColor, BOTTOM_COLOR}, null, Shader.TileMode.CLAMP));
        }
        paint.setAlpha((int) (255 * alpha));
        canvas.save();
        canvas.translate(cx, cy);
        canvas.drawCircle(0, 0, ring, paint);
        canvas.restore();
    }
}
