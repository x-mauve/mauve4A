package app.exteraless.aether.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Locale;
import java.util.TimeZone;

public class AetherTextTest {

    @Test
    public void groupsDigitsLikeTheLanguage() {
        assertEquals("250,000", AetherText.number(250_000, Locale.ENGLISH));
        assertEquals("250\u00a0000", AetherText.number(250_000, new Locale("ru")));
    }

    private static void assertDuration(int number, String unit, long seconds) {
        AetherText.Duration duration = AetherText.Duration.of(seconds);
        assertEquals(unit, duration.unit);
        assertEquals(number, duration.number);
    }

    @Test
    public void tellsATimeInItsLargestUnit() {
        assertDuration(15, "Seconds", 15);
        assertDuration(1, "Minutes", 60);
        assertDuration(90, "Seconds", 90);
        assertDuration(30, "Minutes", 1800);
        assertDuration(1, "Hours", 3600);
        assertDuration(1, "Days", 86_400);
        assertDuration(365, "Days", 31_536_000);
        assertDuration(0, "Seconds", 0);
    }

    @Test
    public void namesALanguageInItself() {
        assertEquals("English", AetherText.languageName("en"));
        assertEquals("Русский", AetherText.languageName("ru"));
        assertEquals("xx", AetherText.languageName("xx"));
        assertEquals("not a language", AetherText.languageName("not a language"));
    }

    @Test
    public void knowsWhetherATimeIsOfToday() {
        TimeZone zone = TimeZone.getTimeZone("GMT+5");
        long now = 1_764_633_600; // Dec 2, 2025, 05:00 there
        assertTrue(AetherText.isSameDay(now - 5 * 3600, now, zone));
        assertFalse(AetherText.isSameDay(now - 5 * 3600 - 1, now, zone));
        assertTrue(AetherText.isSameDay(now + 19 * 3600 - 1, now, zone));
        assertFalse(AetherText.isSameDay(now - 365 * 86_400, now, zone));
    }
}
