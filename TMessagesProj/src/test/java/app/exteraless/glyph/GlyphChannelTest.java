package app.exteraless.glyph;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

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

    @Test
    public void matrixHasOneChannelPerLed() {
        GlyphChannel[] channels = GlyphChannel.matrix(25);
        assertEquals(625, channels.length);
        boolean[] seen = new boolean[625];
        for (GlyphChannel channel : channels) {
            assertEquals(625, channel.count);
            assertEquals(8, channel.segmentCount);
            assertTrue("position " + channel.position,
                    channel.position >= 0 && channel.position <= 1);
            assertFalse("duplicate index " + channel.index, seen[channel.index]);
            seen[channel.index] = true;
        }
    }

    @Test
    public void matrixStartsAtTheCenter() {
        GlyphChannel center = GlyphChannel.matrix(25)[12 * 25 + 12];
        assertEquals(0, center.position, 0.0);
        assertEquals(0, center.index);
    }

    @Test
    public void matrixRunsClockwiseFromTwelve() {
        GlyphChannel[] channels = GlyphChannel.matrix(25);
        int above = channels[0 * 25 + 12].index;
        int right = channels[12 * 25 + 24].index;
        int below = channels[24 * 25 + 12].index;
        int left = channels[12 * 25 + 0].index;
        assertTrue("above " + above + " before right " + right, above < right);
        assertTrue("right " + right + " before below " + below, right < below);
        assertTrue("below " + below + " before left " + left, below < left);
    }

    @Test
    public void matrixCornerIsTheEndOfThePath() {
        assertEquals(1, GlyphChannel.matrix(25)[0].position, 0.0);
    }

    @Test
    public void matrixSplitsTheCircleIntoSectors() {
        GlyphChannel[] channels = GlyphChannel.matrix(25);
        assertEquals(2, channels[12 * 25 + 24].segment);
        assertEquals(4, channels[24 * 25 + 12].segment);
        assertEquals(6, channels[12 * 25 + 0].segment);
    }

    @Test
    public void matrixSizesFollowThePanel() {
        assertEquals(169, GlyphChannel.matrix(13).length);
    }

    @Test
    public void ringStartsAtTopCenter() {
        for (int side : new int[]{13, 25}) {
            GlyphChannel[] ring = GlyphChannel.ring(side);
            assertEquals("side " + side, 0, ring[side / 2].index);
        }
    }

    @Test
    public void ringNumbersEveryLedOnce() {
        for (int side : new int[]{13, 25}) {
            GlyphChannel[] ring = GlyphChannel.ring(side);
            int count = 0;
            for (GlyphChannel channel : ring) {
                if (channel != null) {
                    count++;
                }
            }
            boolean[] seen = new boolean[count];
            for (GlyphChannel channel : ring) {
                if (channel == null) {
                    continue;
                }
                assertEquals("side " + side, count, channel.count);
                assertEquals("side " + side, 0, channel.segment);
                assertEquals("side " + side, 1, channel.segmentCount);
                assertFalse("duplicate index " + channel.index, seen[channel.index]);
                seen[channel.index] = true;
            }
            for (int i = 0; i < count; i++) {
                assertTrue("side " + side + " misses index " + i, seen[i]);
            }
        }
    }

    @Test
    public void ringSkipsCornersAndCenter() {
        assertNull(GlyphChannel.ring(25)[0]);
        assertNull(GlyphChannel.ring(25)[12 * 25 + 12]);
        assertNull(GlyphChannel.ring(13)[0]);
        assertNull(GlyphChannel.ring(13)[6 * 13 + 6]);
    }

    @Test
    public void ringRunsClockwiseFromTwelve() {
        GlyphChannel[] ring = GlyphChannel.ring(25);
        int right = ring[12 * 25 + 24].index;
        int below = ring[24 * 25 + 12].index;
        int left = ring[12 * 25 + 0].index;
        assertTrue("right " + right + " before below " + below, right < below);
        assertTrue("below " + below + " before left " + left, below < left);
    }
}
