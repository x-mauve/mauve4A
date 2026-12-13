package app.exteraless.glyph;

import java.util.Arrays;

/**
 * Scrolling loudness bars for the Glyph Matrix, like a voice message waveform:
 * the newest bar sits on the right and the older ones move left. Free of
 * Android types so the frame math runs on the plain JVM.
 */
final class GlyphMatrixBars {

    /** How long one bar keeps its level before the bars shift one place left. */
    static final long BAR_MS = 120;

    private final int side;
    private final int count;
    private final int barWidth;
    private final int gap;
    private final int firstColumn;
    private final int maxHalf;
    /** Level of each bar, 0..1, oldest first. */
    private final float[] levels;
    /** The last 120 ms slot the bars were shifted for. */
    private long step;

    GlyphMatrixBars(int side) {
        if (side == 13) {
            count = 7;
            barWidth = 1;
            gap = 1;
            firstColumn = 0;
            maxHalf = 4;
        } else if (side == 25) {
            count = 8;
            barWidth = 2;
            gap = 1;
            firstColumn = 1;
            maxHalf = 8;
        } else {
            throw new IllegalArgumentException("glyph bars need a 13 or 25 matrix, got " + side);
        }
        this.side = side;
        levels = new float[count];
    }

    /** Drops the history, so the next recording starts empty. */
    void reset() {
        Arrays.fill(levels, 0f);
        step = 0;
    }

    /** Draws the bars for a sample at tMs; level is 0..1, brightness 0..4095. */
    void render(long tMs, float level, int brightness, int[] out) {
        if (out.length != side * side) {
            throw new IllegalArgumentException("glyph frame must hold " + (side * side) + " LEDs");
        }
        long now = Math.max(0L, tMs) / BAR_MS;
        float value = Math.max(0f, Math.min(1f, level));
        int bright = Math.max(0, Math.min(GlyphEffects.MAX_BRIGHTNESS, brightness));
        if (now > step) {
            int shift = (int) Math.min(now - step, count);
            if (shift >= count) {
                Arrays.fill(levels, 0f);
            } else {
                System.arraycopy(levels, shift, levels, 0, count - shift);
                Arrays.fill(levels, count - shift, count, 0f);
            }
            step = now;
        }
        // A bar keeps the peak of its 120 ms, so a quieter sample never lowers it.
        levels[count - 1] = Math.max(levels[count - 1], value);
        Arrays.fill(out, 0);
        int center = side / 2;
        for (int bar = 0; bar < count; bar++) {
            int half = Math.round(levels[bar] * maxHalf);
            int column = firstColumn + bar * (barWidth + gap);
            for (int row = center - half; row <= center + half; row++) {
                int base = row * side + column;
                for (int w = 0; w < barWidth; w++) {
                    out[base + w] = bright;
                }
            }
        }
    }
}
