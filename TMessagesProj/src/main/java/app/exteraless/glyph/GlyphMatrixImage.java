package app.exteraless.glyph;

/**
 * A Glyph Matrix picture as one brightness level per LED, row by row. Kept free
 * of Android and SDK types so the frame math runs on the plain JVM.
 */
final class GlyphMatrixImage {

    private static final int MAX_LEVEL = 4095;

    /** The left chevron is drawn at 55% opacity in the app icon. */
    private static final int DIM_PERCENT = 55;

    private static final byte LEVEL_OFF = 0;
    private static final byte LEVEL_DIM = 1;
    private static final byte LEVEL_BRIGHT = 2;

    final int side;

    private final byte[] levels;

    private GlyphMatrixImage(int side, byte[] levels) {
        this.side = side;
        this.levels = levels;
    }

    /**
     * Reads a picture drawn as square rows of '.', '-' and '#'. The images are
     * compile-time constants, so a bad one is a programming error and throws.
     */
    static GlyphMatrixImage parse(String[] rows) {
        int side = rows.length;
        byte[] levels = new byte[side * side];
        for (int row = 0; row < side; row++) {
            String line = rows[row];
            if (line == null || line.length() != side) {
                throw new IllegalArgumentException("glyph image row " + row + " is not " + side + " wide");
            }
            for (int col = 0; col < side; col++) {
                char c = line.charAt(col);
                byte level;
                if (c == '#') {
                    level = LEVEL_BRIGHT;
                } else if (c == '-') {
                    level = LEVEL_DIM;
                } else if (c == '.') {
                    level = LEVEL_OFF;
                } else {
                    throw new IllegalArgumentException("glyph image has an unknown char '" + c + "'");
                }
                levels[row * side + col] = level;
            }
        }
        return new GlyphMatrixImage(side, levels);
    }

    /** Writes the LED frame for the given brightness, 0..4095. */
    void render(int brightness, int[] out) {
        int bright = Math.max(0, Math.min(MAX_LEVEL, brightness));
        int dim = bright * DIM_PERCENT / 100;
        if (out.length != levels.length) {
            throw new IllegalArgumentException("glyph frame must hold " + levels.length + " LEDs");
        }
        for (int i = 0; i < levels.length; i++) {
            byte level = levels[i];
            out[i] = level == LEVEL_BRIGHT ? bright : level == LEVEL_DIM ? dim : 0;
        }
    }

    /**
     * Writes the frame at time tMs, each pixel lit as bright as the effect
     * makes its channel.
     */
    void render(GlyphEffect effect, long tMs, GlyphChannel[] channels, int[] out) {
        if (channels.length != levels.length || out.length != levels.length) {
            throw new IllegalArgumentException("glyph frame must hold " + levels.length + " LEDs");
        }
        for (int i = 0; i < levels.length; i++) {
            byte level = levels[i];
            if (level == LEVEL_OFF) {
                out[i] = 0;
                continue;
            }
            int bright = Math.max(0, Math.min(MAX_LEVEL, effect.brightness(tMs, channels[i])));
            int dim = bright * DIM_PERCENT / 100;
            out[i] = level == LEVEL_BRIGHT ? bright : dim;
        }
    }
}
