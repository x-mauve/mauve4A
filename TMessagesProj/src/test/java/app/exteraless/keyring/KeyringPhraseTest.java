package app.exteraless.keyring;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

import app.exteraless.keyring.KeyringPhrase.Problem;

public class KeyringPhraseTest {

    /** The frozen example of Aether, {@code internal/archivekey/testdata/vectors.json}. */
    @Test
    public void hasTheFormOfAether() {
        assertEquals("Ёлка и café", KeyringPhrase.of("\u00a0Е\u0308лка и cafe\u0301 ").toText());
    }

    @Test
    public void keepsCaseAndSpacesInside() {
        assertEquals("Quiet  Harbor", KeyringPhrase.of("  Quiet  Harbor ").toText());
    }

    @Test
    public void cutsOnlyUnicodeWhiteSpace() {
        assertEquals("a", KeyringPhrase.of("\u0085\u2003a\u3000").toText());
        assertEquals("a\u200b", KeyringPhrase.of("a\u200b").toText());     // not White_Space
        assertEquals("\u001ca", KeyringPhrase.of("\u001ca").toText());     // isWhitespace() says yes, Unicode no
    }

    @Test
    public void refusesEmptyAndTooLong() {
        assertEquals(Problem.EMPTY, KeyringPhrase.check(" \u3000\n"));
        assertEquals(Problem.NONE, KeyringPhrase.check("я".repeat(512)));  // 1024 bytes
        assertEquals(Problem.TOO_LONG, KeyringPhrase.check("я".repeat(512) + "a"));
        assertNull(KeyringPhrase.of(""));
        assertNull(KeyringPhrase.of("я".repeat(513)));
    }

    @Test
    public void readsAViewAsWellAsAString() {
        assertEquals("abc", KeyringPhrase.of(new StringBuilder(" abc ")).toText());
    }

    @Test
    public void takesTheBytesOfTheVaultAsTheyAre() {
        byte[] utf8 = " x ".getBytes(StandardCharsets.UTF_8);
        KeyringPhrase phrase = KeyringPhrase.fromBytes(utf8);
        assertTrue(phrase.bytes() == utf8);
        assertEquals(" x ", phrase.toText());
    }

    @Test
    public void comparesByContent() {
        assertTrue(KeyringPhrase.of("one").sameAs(KeyringPhrase.of(" one ")));
        assertFalse(KeyringPhrase.of("one").sameAs(KeyringPhrase.of("One")));
    }

    @Test
    public void closingWipes() {
        KeyringPhrase phrase = KeyringPhrase.of("test words");
        byte[] bytes = phrase.bytes();
        phrase.close();
        assertArrayEquals(new byte[bytes.length], bytes);
        assertThrows(IllegalStateException.class, phrase::toText);
        assertThrows(IllegalStateException.class, phrase::bytes);
        assertThrows(IllegalStateException.class, () -> phrase.sameAs(KeyringPhrase.of("test words")));
        phrase.close();
    }

    @Test
    public void doesNotTellItselfInToString() {
        assertFalse(KeyringPhrase.of("test words").toString().contains("test words"));
    }
}
