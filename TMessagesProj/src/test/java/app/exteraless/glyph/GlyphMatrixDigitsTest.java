package app.exteraless.glyph;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GlyphMatrixDigitsTest {

    private static final int[] SIDES = {13, 25};
    private static final int[] NUMBERS = {1, 7, 10, 42, 99, 100, 1000};

    @Test
    public void everyNumberFitsThePanel() {
        for (int side : SIDES) {
            for (int number : NUMBERS) {
                String[] rows = GlyphMatrixDigits.rows(number, side);
                assertNotNull(number + " on " + side, rows);
                assertEquals(number + " on " + side, side, rows.length);
                boolean lit = false;
                for (String row : rows) {
                    assertEquals(number + " on " + side, side, row.length());
                    for (int col = 0; col < row.length(); col++) {
                        char c = row.charAt(col);
                        assertTrue(number + " on " + side + " has '" + c + "'",
                                c == '.' || c == '#');
                        lit |= c == '#';
                    }
                }
                assertTrue(number + " on " + side + " is dark", lit);
                assertEquals(side, GlyphMatrixImage.parse(rows).side);
            }
        }
    }

    @Test
    public void countsPastTheRangeShowTheSame() {
        for (int side : SIDES) {
            assertArrayEquals(GlyphMatrixDigits.rows(100, side),
                    GlyphMatrixDigits.rows(1000, side));
            assertArrayEquals(GlyphMatrixDigits.rows(1, side), GlyphMatrixDigits.rows(0, side));
            assertArrayEquals(GlyphMatrixDigits.rows(1, side), GlyphMatrixDigits.rows(-5, side));
        }
    }

    @Test
    public void unknownSideHasNoPicture() {
        assertNull(GlyphMatrixDigits.rows(1, 0));
        assertNull(GlyphMatrixDigits.rows(1, 12));
        assertNull(GlyphMatrixDigits.rows(1, 24));
    }

    @Test
    public void numberIsCentered() {
        for (int side : SIDES) {
            for (int number : NUMBERS) {
                String[] rows = GlyphMatrixDigits.rows(number, side);
                int left = side;
                int right = -1;
                for (String row : rows) {
                    for (int col = 0; col < side; col++) {
                        if (row.charAt(col) == '#') {
                            left = Math.min(left, col);
                            right = Math.max(right, col);
                        }
                    }
                }
                int leftMargin = left;
                int rightMargin = side - 1 - right;
                assertTrue(number + " on " + side + ": " + leftMargin + " vs " + rightMargin,
                        Math.abs(leftMargin - rightMargin) <= 1);
            }
        }
    }

    @Test
    public void eightIsDrawnFromTheFont() {
        String[] glyph = {"###", "#.#", "###", "#.#", "###"};
        String[] rows = GlyphMatrixDigits.rows(8, 13);
        for (int row = 0; row < glyph.length; row++) {
            assertEquals("row " + row, glyph[row], rows[4 + row].substring(5, 8));
        }
    }
}
