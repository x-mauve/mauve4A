package app.exteraless.glyph;

/**
 * What the Glyph Matrix draws for one play. Immutable and free of Android
 * types so the rules stay unit-testable.
 */
final class GlyphMatrixScene {

    enum Kind { ICON, NUMBER, VOICE, TIMER, FULL }

    /** The event picture, the plain case for every event and every strip phone. */
    static final GlyphMatrixScene ICON = new GlyphMatrixScene(Kind.ICON, 0, null, null);

    /** Draws the effect over the whole panel instead of over the event picture. */
    static final GlyphMatrixScene FULL = new GlyphMatrixScene(Kind.FULL, 0, null, null);

    final Kind kind;
    /** The unread number for NUMBER, 0 otherwise. */
    final int number;
    /** The voice level effect for VOICE, null otherwise. */
    final GlyphEffect level;
    /** Brightness of the icon or bars, null when the scene does not use it. */
    final GlyphEffect light;

    private GlyphMatrixScene(Kind kind, int number, GlyphEffect level, GlyphEffect light) {
        this.kind = kind;
        this.number = number;
        this.level = level;
        this.light = light;
    }

    static GlyphMatrixScene number(int number) {
        return new GlyphMatrixScene(Kind.NUMBER, number, null, null);
    }

    static GlyphMatrixScene voice(GlyphEffect level, GlyphEffect light) {
        return new GlyphMatrixScene(Kind.VOICE, 0, level, light);
    }

    static GlyphMatrixScene timer(GlyphEffect light) {
        return new GlyphMatrixScene(Kind.TIMER, 0, null, light);
    }
}
