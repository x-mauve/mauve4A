package app.exteraless.glyph;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

public class GlyphMatrixBarsTest {

    private static int[] silenceFrame(int side, int brightness) {
        int[] expected = new int[side * side];
        int center = side / 2;
        int count = side == 13 ? 7 : 8;
        int width = side == 13 ? 1 : 2;
        int start = side == 13 ? 0 : 1;
        for (int bar = 0; bar < count; bar++) {
            int column = start + bar * (width + 1);
            for (int w = 0; w < width; w++) {
                expected[center * side + column + w] = brightness;
            }
        }
        return expected;
    }

    private static int litInColumn(int[] frame, int side, int column) {
        int lit = 0;
        for (int row = 0; row < side; row++) {
            if (frame[row * side + column] != 0) {
                lit++;
            }
        }
        return lit;
    }

    @Test
    public void silenceLightsTheMiddleRowOfTheBars() {
        for (int side : new int[]{13, 25}) {
            int[] frame = new int[side * side];
            new GlyphMatrixBars(side).render(0, 0f, 4095, frame);
            assertArrayEquals("side " + side, silenceFrame(side, 4095), frame);
        }
    }

    @Test
    public void fullLevelGivesTheRightBarItsHeight() {
        int[] frame13 = new int[13 * 13];
        new GlyphMatrixBars(13).render(0, 1f, 4095, frame13);
        assertEquals(9, litInColumn(frame13, 13, 12));

        int[] frame25 = new int[25 * 25];
        new GlyphMatrixBars(25).render(0, 1f, 4095, frame25);
        assertEquals(17, litInColumn(frame25, 25, 22));
        assertEquals(17, litInColumn(frame25, 25, 23));
    }

    @Test
    public void theBarMovesLeftAfterBarMs() {
        int side = 13;
        GlyphMatrixBars bars = new GlyphMatrixBars(side);
        int[] frame = new int[side * side];
        bars.render(0, 1f, 4095, frame);
        bars.render(GlyphMatrixBars.BAR_MS, 0f, 4095, frame);
        assertEquals(9, litInColumn(frame, side, 10));
        assertEquals(1, litInColumn(frame, side, 12));
        assertEquals(1, litInColumn(frame, side, 0));
    }

    @Test
    public void aQuieterSampleKeepsThePeakOfItsSlot() {
        GlyphMatrixBars bars = new GlyphMatrixBars(13);
        int[] frame = new int[13 * 13];
        bars.render(0, 1f, 4095, frame);
        bars.render(60, 0.25f, 4095, frame);
        assertEquals(9, litInColumn(frame, 13, 12));
    }

    @Test
    public void aJumpOfManyStepsEmptiesTheHistory() {
        int side = 13;
        GlyphMatrixBars bars = new GlyphMatrixBars(side);
        int[] frame = new int[side * side];
        bars.render(0, 1f, 4095, frame);
        bars.render(GlyphMatrixBars.BAR_MS * 50, 0.5f, 4095, frame);
        // Only the newest bar has the new sample; everything older is silent.
        assertEquals(5, litInColumn(frame, side, 12));
        assertEquals(1, litInColumn(frame, side, 10));
        assertEquals(1, litInColumn(frame, side, 0));
    }

    @Test
    public void resetClearsTheHistory() {
        int side = 13;
        GlyphMatrixBars bars = new GlyphMatrixBars(side);
        int[] frame = new int[side * side];
        bars.render(0, 1f, 4095, frame);
        bars.reset();
        bars.render(0, 0f, 4095, frame);
        assertArrayEquals(silenceFrame(side, 4095), frame);
    }

    @Test
    public void brightnessIsWrittenAsIs() {
        int side = 13;
        GlyphMatrixBars bars = new GlyphMatrixBars(side);
        int[] frame = new int[side * side];
        bars.render(0, 0f, 1234, frame);
        assertArrayEquals(silenceFrame(side, 1234), frame);
        bars.render(0, 1f, 3000, frame);
        assertEquals(3000, frame[(side / 2 - 4) * side + 12]);
    }

    @Test
    public void unknownSideThrows() {
        assertThrows(IllegalArgumentException.class, () -> new GlyphMatrixBars(7));
    }

    @Test
    public void wrongFrameLengthThrows() {
        GlyphMatrixBars bars = new GlyphMatrixBars(13);
        assertThrows(IllegalArgumentException.class, () -> bars.render(0, 0f, 0, new int[168]));
    }
}
