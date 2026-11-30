package app.exteraless.glyph;

/** How bright a rule lights the glyphs, as a percent of full brightness. */
public final class GlyphBrightness {

    /** The levels the slider offers. */
    private static final int[] STEPS = {15, 30, 45, 70, 100};

    public static final GlyphBrightness DEFAULT = of(100);

    /** The level, as a percent of full brightness. */
    public final int percent;

    private GlyphBrightness(int percent) {
        this.percent = percent;
    }

    /** A level at the given percent, clamped to 1..100. */
    public static GlyphBrightness of(int percent) {
        return new GlyphBrightness(Math.max(1, Math.min(100, percent)));
    }

    public static int stepCount() {
        return STEPS.length;
    }

    public static int step(int index) {
        return STEPS[index];
    }

    /** Index of the step closest to this level; a tie goes to the brighter step. */
    public int nearestStep() {
        int best = 0;
        for (int i = 1; i < STEPS.length; i++) {
            if (Math.abs(STEPS[i] - percent) <= Math.abs(STEPS[best] - percent)) {
                best = i;
            }
        }
        return best;
    }

    /** The level basic mode plays: the nearest step. */
    public GlyphBrightness snapped() {
        return of(STEPS[nearestStep()]);
    }

    /** The effect scaled to this level. Full brightness returns the effect itself. */
    GlyphEffect apply(GlyphEffect effect) {
        if (percent == 100) {
            return effect;
        }
        int scale = percent;
        return new GlyphEffect() {
            @Override
            public long durationMs() {
                return effect.durationMs();
            }

            @Override
            public int brightness(long tMs, GlyphChannel channel) {
                return effect.brightness(tMs, channel) * scale / 100;
            }
        };
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof GlyphBrightness && ((GlyphBrightness) o).percent == percent;
    }

    @Override
    public int hashCode() {
        return percent;
    }
}
