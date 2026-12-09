package app.exteraless.glyph;

/** Unread count pictures for the Glyph Matrix, drawn with one 3x5 font. */
final class GlyphMatrixDigits {

    /** Most unread a picture shows; past it the text is "99+". */
    static final int MAX = 99;

    // One glyph per digit, then the plus sign for counts past MAX. Each glyph
    // is three columns wide and five rows tall; a scaled font beats shrinking
    // the notification icon and losing the thin strokes.
    private static final String[][] GLYPHS = {
            {"###", "#.#", "#.#", "#.#", "###"},
            {".#.", "##.", ".#.", ".#.", "###"},
            {"###", "..#", "###", "#..", "###"},
            {"###", "..#", "###", "..#", "###"},
            {"#.#", "#.#", "###", "..#", "..#"},
            {"###", "#..", "###", "..#", "###"},
            {"###", "#..", "###", "#.#", "###"},
            {"###", "..#", "..#", "..#", "..#"},
            {"###", "#.#", "###", "#.#", "###"},
            {"###", "#.#", "###", "..#", "###"},
            {"...", ".#.", "###", ".#.", "..."}
    };

    private static final int PLUS = 10;
    private static final int GLYPH_WIDTH = 3;
    private static final int GLYPH_HEIGHT = 5;
    /** Gap between two glyphs, in font columns. */
    private static final int GLYPH_GAP = 1;

    private GlyphMatrixDigits() {
    }

    /**
     * A side x side picture of the number in the rows format of
     * {@link GlyphMatrixIcons}, or null when the side is unknown. Numbers
     * below 1 show as 1, numbers above MAX show as "99+".
     */
    static String[] rows(int number, int side) {
        if (side != 13 && side != 25) {
            return null;
        }
        int[] glyphs = glyphs(Math.min(Math.max(number, 1), MAX + 1));
        int scale = side == 25 ? 2 : 1;
        int width = glyphs.length * GLYPH_WIDTH * scale
                + (glyphs.length - 1) * GLYPH_GAP * scale;
        int height = GLYPH_HEIGHT * scale;
        int left = (side - width) / 2;
        int top = (side - height) / 2;
        char[][] cells = new char[side][side];
        for (int row = 0; row < side; row++) {
            for (int col = 0; col < side; col++) {
                cells[row][col] = '.';
            }
        }
        for (int i = 0; i < glyphs.length; i++) {
            String[] glyph = GLYPHS[glyphs[i]];
            int glyphLeft = left + i * (GLYPH_WIDTH + GLYPH_GAP) * scale;
            for (int row = 0; row < GLYPH_HEIGHT; row++) {
                for (int col = 0; col < GLYPH_WIDTH; col++) {
                    if (glyph[row].charAt(col) != '#') {
                        continue;
                    }
                    for (int dy = 0; dy < scale; dy++) {
                        for (int dx = 0; dx < scale; dx++) {
                            cells[top + row * scale + dy][glyphLeft + col * scale + dx] = '#';
                        }
                    }
                }
            }
        }
        String[] rows = new String[side];
        for (int row = 0; row < side; row++) {
            rows[row] = new String(cells[row]);
        }
        return rows;
    }

    /** Glyph indices of the text: digits, plus {@link #PLUS} for the plus sign. */
    private static int[] glyphs(int number) {
        String text = number > MAX ? MAX + "+" : String.valueOf(number);
        int[] glyphs = new int[text.length()];
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            glyphs[i] = c == '+' ? PLUS : c - '0';
        }
        return glyphs;
    }
}
