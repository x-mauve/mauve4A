package app.exteraless.keyring.ui;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class KeyringColorsTest {

    private static final int WHITE = 0xffffffff;
    private static final int BLACK = 0xff000000;

    @Test
    public void takesAShareOfTheSecondColor() {
        assertEquals(WHITE, KeyringColors.blend(WHITE, BLACK, 0));
        assertEquals(BLACK, KeyringColors.blend(WHITE, BLACK, 1));
        assertEquals(0xff808080, KeyringColors.blend(WHITE, BLACK, 0.5f));
    }

    @Test
    public void blendsEveryChannel() {
        assertEquals(0xff4080c0, KeyringColors.blend(0xff000080, 0xff80ffff, 0.5f));
        assertEquals(0x80402010, KeyringColors.blend(0x00000000, 0xff804020, 0.5f));
    }

    @Test
    public void followsTheTableOfTheSpec() {
        int card = WHITE;
        int accent = 0xff000000;
        assertEquals(gray(0.88f), KeyringColors.soft(card, accent));
        assertEquals(gray(0.70f), KeyringColors.ring(card, accent));
        assertEquals(gray(0.45f), KeyringColors.secondKey(card, accent));
        assertEquals(gray(0.55f), KeyringColors.dashedKey(card, accent));
        assertEquals(gray(0.90f), KeyringColors.redSoft(card, accent));
        assertEquals(gray(0.40f), KeyringColors.secondGrayKey(card, accent));
    }

    private static int gray(float light) {
        int channel = Math.round(255 * light);
        return 0xff000000 | channel << 16 | channel << 8 | channel;
    }
}
