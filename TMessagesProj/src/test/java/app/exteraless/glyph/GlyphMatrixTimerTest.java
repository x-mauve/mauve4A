package app.exteraless.glyph;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GlyphMatrixTimerTest {

    @Test
    public void timerStartsDarkWithTheMicrophoneLit() {
        int side = 13;
        GlyphMatrixTimer timer = new GlyphMatrixTimer(side);
        int[] frame = new int[side * side];
        timer.render(GlyphEffects.RECORDING_TIMER, GlyphEffects.SOLID, 0, frame);
        GlyphChannel[] ring = GlyphChannel.ring(side);
        for (int i = 0; i < ring.length; i++) {
            if (ring[i] != null) {
                assertEquals("ring led " + i, 0, frame[i]);
            }
        }
        // The dim microphone is 55% of full brightness.
        assertEquals(2252, frame[6 * side + 6]);
    }

    @Test
    public void timerFillsClockwiseOverTheMinute() {
        int side = 25;
        GlyphMatrixTimer timer = new GlyphMatrixTimer(side);
        int[] frame = new int[side * side];
        int right = 12 * side + 24;
        int left = 12 * side + 0;

        timer.render(GlyphEffects.RECORDING_TIMER, GlyphEffects.SOLID, 30000, frame);
        assertTrue(frame[right] > 0);
        assertEquals(0, frame[left]);

        timer.render(GlyphEffects.RECORDING_TIMER, GlyphEffects.SOLID, 59999, frame);
        assertTrue(frame[left] > 0);
    }
}
