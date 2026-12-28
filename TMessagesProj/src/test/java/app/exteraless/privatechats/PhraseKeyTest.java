package app.exteraless.privatechats;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

public class PhraseKeyTest {

    private static final byte[] SALT = new byte[16];

    static {
        for (int i = 0; i < SALT.length; i++) {
            SALT[i] = (byte) i;
        }
    }

    // First block of the PBKDF2-HMAC-SHA256 vector from RFC 7914, section 11
    @Test
    public void derivesTheStandardVector() {
        assertEquals("55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc",
                hex(PhraseKey.derive("passwd", "salt".getBytes(StandardCharsets.UTF_8), 1)));
    }

    @Test
    public void ignoresCaseAndOuterSpaces() {
        assertEquals("0ec389e4c526148d3122582a42f0132142aba53f3e23d7fe8ec87f8f42f61953",
                hex(PhraseKey.derive("  Секретная Фраза ", SALT, 10_000)));
        assertArrayEquals(PhraseKey.derive("секретная фраза", SALT, 10), PhraseKey.derive("Секретная фраза\u00a0", SALT, 10));
    }

    @Test
    public void composedAndDecomposedLettersAreTheSame() {
        assertEquals(PhraseKey.normalize("мой чай"), PhraseKey.normalize("мои\u0306 чаи\u0306"));
    }

    @Test
    public void countsCharactersAfterTrimming() {
        assertFalse(PhraseKey.isLongEnough("  123  "));
        assertTrue(PhraseKey.isLongEnough("1234"));
        assertFalse(PhraseKey.isLongEnough("😀😀"));
        assertFalse(PhraseKey.isLongEnough(null));
        assertFalse(PhraseKey.canBeOldPhrase("  1234567  "));
        assertTrue(PhraseKey.canBeOldPhrase("12345678"));
        assertFalse(PhraseKey.canBeOldPhrase(null));
    }

    @Test
    public void checkValueIsNotTheKey() {
        final byte[] key = PhraseKey.derive("passwd", SALT, 1);
        assertEquals(32, PhraseKey.check(key).length);
        assertFalse(hex(key).equals(hex(PhraseKey.check(key))));
        assertArrayEquals(PhraseKey.check(key), PhraseKey.check(key.clone()));
    }

    private static String hex(byte[] bytes) {
        final StringBuilder out = new StringBuilder();
        for (byte b : bytes) {
            out.append(String.format("%02x", b));
        }
        return out.toString();
    }
}
