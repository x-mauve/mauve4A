package app.exteraless.aether;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AetherLinksTest {

    private static boolean isAllowed(String link) {
        return AetherLinks.isAllowed(link, "aetherBot");
    }

    @Test
    public void allowsTheBot() {
        assertTrue(isAllowed("https://t.me/aetherBot"));
        assertTrue(isAllowed("https://t.me/aetherBot?start=s_connect"));
        assertTrue(isAllowed("https://t.me/AETHERbot?start=a-B_9"));
    }

    @Test
    public void refusesEverythingElse() {
        assertFalse(isAllowed(null));
        assertFalse(isAllowed(""));
        assertFalse(isAllowed("https://t.me/"));
        assertFalse(isAllowed("https://t.me/anotherBot"));
        assertFalse(isAllowed("https://t.me/aetherBot2"));
        assertFalse(isAllowed("https://t.me/aetherBot/app"));
        assertFalse(isAllowed("https://evil.com/aetherBot"));
        assertFalse(isAllowed("https://t.me.evil.com/aetherBot"));
        assertFalse(isAllowed("https://t.me@evil.com/aetherBot"));
        assertFalse(isAllowed("https://t.me:8443/aetherBot"));
        assertFalse(isAllowed("http://t.me/aetherBot"));
        assertFalse(isAllowed("tg://resolve?domain=aetherBot"));
    }

    @Test
    public void refusesOtherParameters() {
        assertFalse(isAllowed("https://t.me/aetherBot?startgroup=x"));
        assertFalse(isAllowed("https://t.me/aetherBot?start=x&startapp=y"));
        assertFalse(isAllowed("https://t.me/aetherBot?start="));
        assertFalse(isAllowed("https://t.me/aetherBot?start=x#y"));
        assertFalse(isAllowed("https://t.me/aetherBot?start=x\n"));
    }
}
