package app.exteraless.aether.ui;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Locale;

public class AetherTextTest {

    @Test
    public void groupsDigitsLikeTheLanguage() {
        assertEquals("250,000", AetherText.number(250_000, Locale.ENGLISH));
        assertEquals("250\u00a0000", AetherText.number(250_000, new Locale("ru")));
    }
}
