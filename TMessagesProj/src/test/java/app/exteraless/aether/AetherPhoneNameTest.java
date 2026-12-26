package app.exteraless.aether;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class AetherPhoneNameTest {

    @Test
    public void prefersTheNameTheOwnerGave() {
        assertEquals("Nina's phone", AetherPhoneName.pick(" Nina's phone ", "Google", "Pixel 8"));
    }

    @Test
    public void fallsBackToTheModel() {
        assertEquals("Google Pixel 8", AetherPhoneName.pick(null, "Google", "Pixel 8"));
        assertEquals("Nothing A065", AetherPhoneName.pick("  ", "Nothing", "Nothing A065"));
        assertEquals("Pixel 8", AetherPhoneName.pick(null, null, "Pixel 8"));
    }

    /** The server refuses a longer name and one with control characters. */
    @Test
    public void fitsTheContract() {
        assertEquals("ab", AetherPhoneName.pick("a\n\u0007b\u0085", "Google", "Pixel 8"));
        String emoji = new String(Character.toChars(0x1F4F1));
        assertEquals(emoji.repeat(64), AetherPhoneName.pick(emoji.repeat(70), "Google", "Pixel 8"));
        assertEquals("Android", AetherPhoneName.pick("\n", "", ""));
    }
}
