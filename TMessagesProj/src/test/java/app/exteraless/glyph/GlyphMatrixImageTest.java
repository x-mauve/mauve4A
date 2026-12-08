package app.exteraless.glyph;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

public class GlyphMatrixImageTest {

    private static final String[] SMALL = {"#-.", "...", ".#."};

    @Test
    public void renderUsesFullBrightAndIntegerDim() {
        GlyphMatrixImage image = GlyphMatrixImage.parse(SMALL);
        int[] frame = new int[9];
        image.render(4095, frame);
        assertArrayEquals(new int[]{4095, 2252, 0, 0, 0, 0, 0, 4095, 0}, frame);
        image.render(1000, frame);
        assertArrayEquals(new int[]{1000, 550, 0, 0, 0, 0, 0, 1000, 0}, frame);
    }

    @Test
    public void renderClampsBrightness() {
        GlyphMatrixImage image = GlyphMatrixImage.parse(SMALL);
        int[] frame = new int[9];
        image.render(5000, frame);
        assertEquals(4095, frame[0]);
        image.render(-1, frame);
        assertEquals(0, frame[0]);
        assertEquals(0, frame[1]);
    }

    @Test
    public void parseRejectsARowOfTheWrongLength() {
        assertThrows(IllegalArgumentException.class,
                () -> GlyphMatrixImage.parse(new String[]{"##", "#"}));
    }

    @Test
    public void parseRejectsAnUnknownChar() {
        assertThrows(IllegalArgumentException.class,
                () -> GlyphMatrixImage.parse(new String[]{"#x", ".."}));
    }

    @Test
    public void renderRejectsAFrameOfTheWrongLength() {
        GlyphMatrixImage image = GlyphMatrixImage.parse(SMALL);
        assertThrows(IllegalArgumentException.class, () -> image.render(4095, new int[8]));
    }

    @Test
    public void logoPicturesFitTheirSides() {
        GlyphMatrixImage phone3 = GlyphMatrixImage.parse(GlyphMatrixIcons.logo(25));
        assertEquals(25, phone3.side);
        GlyphMatrixImage phone4aPro = GlyphMatrixImage.parse(GlyphMatrixIcons.logo(13));
        assertEquals(13, phone4aPro.side);
        assertNull(GlyphMatrixIcons.logo(7));
    }
}
