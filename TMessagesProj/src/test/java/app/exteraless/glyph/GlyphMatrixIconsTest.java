package app.exteraless.glyph;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GlyphMatrixIconsTest {

    private static final int[] SIDES = {25, 13};

    private static GlyphEvent[] eventsWithNull() {
        GlyphEvent[] values = GlyphEvent.values();
        GlyphEvent[] all = new GlyphEvent[values.length + 1];
        System.arraycopy(values, 0, all, 0, values.length);
        return all;
    }

    private static boolean lit(char c) {
        return c == '#' || c == '-';
    }

    @Test
    public void everyEventHasAParsablePictureOnBothPanels() {
        for (GlyphEvent event : eventsWithNull()) {
            for (int side : SIDES) {
                String[] rows = GlyphMatrixIcons.forEvent(event, side);
                assertNotNull(event + " on " + side, rows);
                assertEquals(side, GlyphMatrixImage.parse(rows).side);
            }
        }
    }

    @Test
    public void everyIconLightsAtLeastOneLed() {
        for (GlyphEvent event : GlyphEvent.values()) {
            for (int side : SIDES) {
                int count = 0;
                for (String row : GlyphMatrixIcons.forEvent(event, side)) {
                    for (int col = 0; col < row.length(); col++) {
                        if (lit(row.charAt(col))) {
                            count++;
                        }
                    }
                }
                assertTrue(event + " on " + side + " is dark", count > 0);
            }
        }
    }

    @Test
    public void everyLitLedLiesOnTheRoundMatrix() {
        for (GlyphEvent event : GlyphEvent.values()) {
            for (int side : SIDES) {
                String[] rows = GlyphMatrixIcons.forEvent(event, side);
                double radius = side / 2.0 - 0.5;
                for (int row = 0; row < side; row++) {
                    for (int col = 0; col < side; col++) {
                        if (!lit(rows[row].charAt(col))) {
                            continue;
                        }
                        double distance = Math.hypot(row - (side - 1) / 2.0, col - (side - 1) / 2.0);
                        assertTrue(event + " on " + side + " lights (" + row + ", " + col + ")",
                                distance <= radius);
                    }
                }
            }
        }
    }

    @Test
    public void unknownSideHasNoIcon() {
        assertNull(GlyphMatrixIcons.forEvent(GlyphEvent.MESSAGE, 7));
    }

    @Test
    public void timerPicturesAreSquareAndDim() {
        for (int side : SIDES) {
            String[] rows = GlyphMatrixIcons.timer(side);
            assertNotNull("side " + side, rows);
            assertEquals(side, rows.length);
            for (String row : rows) {
                assertEquals(side, row.length());
                assertFalse("bright pixel in the timer on " + side, row.indexOf('#') >= 0);
            }
        }
    }

    @Test
    public void timerPicturesStayOffTheRing() {
        for (int side : SIDES) {
            String[] rows = GlyphMatrixIcons.timer(side);
            GlyphChannel[] ring = GlyphChannel.ring(side);
            for (int row = 0; row < side; row++) {
                for (int col = 0; col < side; col++) {
                    if (!lit(rows[row].charAt(col))) {
                        continue;
                    }
                    assertNull("timer on " + side + " lights (" + row + ", " + col + ")",
                            ring[row * side + col]);
                }
            }
        }
    }

    @Test
    public void unknownSideHasNoTimer() {
        assertNull(GlyphMatrixIcons.timer(7));
    }
}
