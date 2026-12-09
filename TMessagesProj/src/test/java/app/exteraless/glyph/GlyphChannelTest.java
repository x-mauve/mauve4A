package app.exteraless.glyph;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class GlyphChannelTest {

    @Test
    public void layoutSpreadsPositionsOverTheStrip() {
        GlyphChannel[] channels = GlyphChannel.layout(3, 2);
        assertEquals(5, channels.length);
        double[] positions = {0, 0.25, 0.5, 0.75, 1};
        for (int i = 0; i < positions.length; i++) {
            assertEquals("channel " + i, positions[i], channels[i].position, 0.0);
        }
    }

    @Test
    public void oneChannelStartsAtZero() {
        assertEquals(0, GlyphChannel.layout(1)[0].position, 0.0);
    }
}
