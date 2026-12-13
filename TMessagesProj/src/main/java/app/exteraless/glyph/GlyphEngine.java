package app.exteraless.glyph;

import java.util.Set;

/** Drives the glyph hardware of one device kind. Methods are safe to call from any thread. */
interface GlyphEngine {

    /** Binds to the system glyph service. */
    void start();

    /** Turns the glyphs off, releases them and unbinds. */
    void stop();

    /**
     * Plays an effect on the given zones, replacing whatever is playing.
     * {@code event} is what the effect is for; null means no specific event,
     * like a brightness check from the settings. {@code scene} is what the Glyph
     * Matrix draws for the play, null treated as {@link GlyphMatrixScene#ICON};
     * strip phones ignore it.
     */
    void play(Set<String> zoneIds, GlyphEffect effect, GlyphEvent event, GlyphMatrixScene scene);

    void stopEffect();
}
