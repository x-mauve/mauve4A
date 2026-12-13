package app.exteraless.glyph;

/**
 * The recording timer on the Glyph Matrix: a dim microphone in the middle and
 * a ring around the edge that fills clockwise over a minute.
 */
final class GlyphMatrixTimer {

    private final GlyphMatrixImage image;
    private final GlyphChannel[] channels;
    private final GlyphChannel[] ring;

    GlyphMatrixTimer(int side) {
        String[] rows = GlyphMatrixIcons.timer(side);
        if (rows == null) {
            throw new IllegalArgumentException("glyph timer needs a 13 or 25 matrix, got " + side);
        }
        image = GlyphMatrixImage.parse(rows);
        channels = GlyphChannel.matrix(side);
        ring = GlyphChannel.ring(side);
    }

    /** Draws the microphone under the ring, whose LEDs follow the ring effect. */
    void render(GlyphEffect ringEffect, GlyphEffect light, long tMs, int[] out) {
        image.render(light, tMs, channels, out);
        for (int i = 0; i < ring.length; i++) {
            GlyphChannel channel = ring[i];
            if (channel == null) {
                continue;
            }
            out[i] = Math.max(0, Math.min(GlyphEffects.MAX_BRIGHTNESS,
                    ringEffect.brightness(tMs, channel)));
        }
    }
}
