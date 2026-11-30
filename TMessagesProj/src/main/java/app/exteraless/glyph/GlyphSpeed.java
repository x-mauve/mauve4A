package app.exteraless.glyph;

import java.util.Locale;

/** How fast a rule plays an animation, in tenths of the normal speed. */
public final class GlyphSpeed {

    public static final int MIN_TENTHS = 1;
    public static final int MAX_TENTHS = 20;

    /** The steps basic mode offers: slow, normal, fast. */
    private static final int[] STEPS = {6, 10, 16};

    public static final GlyphSpeed DEFAULT = of(10);

    /** The speed in tenths: 10 is normal, 5 is half as fast, 20 twice as fast. */
    public final int tenths;

    private GlyphSpeed(int tenths) {
        this.tenths = tenths;
    }

    /** A speed in tenths, clamped to MIN_TENTHS..MAX_TENTHS. */
    public static GlyphSpeed of(int tenths) {
        return new GlyphSpeed(Math.max(MIN_TENTHS, Math.min(MAX_TENTHS, tenths)));
    }

    public static int stepCount() {
        return STEPS.length;
    }

    public static int step(int index) {
        return STEPS[index];
    }

    /** Index of the step closest to this speed; a tie goes to the faster step. */
    public int nearestStep() {
        int best = 0;
        for (int i = 1; i < STEPS.length; i++) {
            if (Math.abs(STEPS[i] - tenths) <= Math.abs(STEPS[best] - tenths)) {
                best = i;
            }
        }
        return best;
    }

    /** The speed basic mode plays: the nearest step. */
    public GlyphSpeed snapped() {
        return of(STEPS[nearestStep()]);
    }

    /** "1.3×". Digits only, so it needs no translation. */
    public String label() {
        return String.format(Locale.US, "%d.%d×", tenths / 10, tenths % 10);
    }

    /** The effect played at this speed. Normal speed returns the effect itself. */
    GlyphEffect apply(GlyphEffect effect) {
        if (tenths == 10) {
            return effect;
        }
        int speed = tenths;
        long duration = effect.durationMs();
        // Rounded up, so the stretched effect is always past the end of the original.
        long scaled = duration < 0 ? -1 : (duration * 10 + speed - 1) / speed;
        return new GlyphEffect() {
            @Override
            public long durationMs() {
                return scaled;
            }

            @Override
            public int brightness(long tMs, GlyphChannel channel) {
                return effect.brightness(tMs * speed / 10, channel);
            }
        };
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof GlyphSpeed && ((GlyphSpeed) o).tenths == tenths;
    }

    @Override
    public int hashCode() {
        return tenths;
    }
}
