package app.exteraless.aether;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class AetherFormatTest {

    @Test
    public void writesMoney() {
        assertEquals("$4.20", AetherFormat.money(420));
        assertEquals("$0.00", AetherFormat.money(0));
        assertEquals("$0.05", AetherFormat.money(5));
        assertEquals("$1,234.56", AetherFormat.money(123456));
        assertEquals("-$1.00", AetherFormat.money(-100));
        assertEquals("-$0.05", AetherFormat.money(-5));
    }

    @Test
    public void namesThePlans() {
        assertEquals("Free", AetherFormat.planName("free"));
        assertEquals("Go", AetherFormat.planName("go"));
        assertEquals("Pro", AetherFormat.planName("pro"));
        assertEquals("Max", AetherFormat.planName("max"));
        assertEquals("Limitless", AetherFormat.planName("limitless"));
        assertEquals("Ultra", AetherFormat.planName("ultra"));
        assertEquals("", AetherFormat.planName(""));
    }
}
