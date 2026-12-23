package app.exteraless.aether;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Set;

public class AetherConfigTest {

    // key.public_spki of vectors.json, a published test key
    private static final String SPKI = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEk9Kp2/v5bpaTLYlOA+26X1iae88R0RZ2nUJMfo1S1KhmLTLaBnEKrH6oFnEfdPCUfM9bPxpc2Pju8mRK/1uBpw==";

    @Test
    public void readsEveryKey() {
        AetherConfig config = AetherConfig.parse("https://aether.test/", "@aetherBot", "a:" + SPKI + ", b:" + SPKI);
        assertEquals("https://aether.test", config.origin);
        assertEquals("aetherBot", config.bot);
        assertEquals(Set.of("a", "b"), config.serverKeys.keySet());
    }

    @Test
    public void isOffWhenSomethingIsMissing() {
        assertNull(AetherConfig.parse("", "aetherBot", "a:" + SPKI));
        assertNull(AetherConfig.parse("https://aether.test", "", "a:" + SPKI));
        assertNull(AetherConfig.parse("https://aether.test", "aetherBot", ""));
    }

    @Test
    public void skipsABrokenKeyAndKeepsTheRest() {
        AetherConfig config = AetherConfig.parse("https://aether.test", "aetherBot", "bad:AAAA,noseparator,a:" + SPKI);
        assertEquals(Set.of("a"), config.serverKeys.keySet());
        assertNull(AetherConfig.parse("https://aether.test", "aetherBot", "bad:AAAA"));
    }

    @Test
    public void refusesAnAddressWithoutEncryption() {
        assertNull(AetherConfig.parse("http://aether.test", "aetherBot", "a:" + SPKI));
    }

    @Test
    public void isOffWhenTheAddressIsBroken() {
        assertNull(AetherConfig.parse("https://", "aetherBot", "a:" + SPKI));
        assertNull(AetherConfig.parse("aether.test", "aetherBot", "a:" + SPKI));
        assertNull(AetherConfig.parse("https://aether.test/#x", "aetherBot", "a:" + SPKI));
    }
}
