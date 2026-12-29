package app.exteraless.keyring;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.Arrays;

/** A phrase in the form Aether uses. Close it after use. */
public final class KeyringPhrase implements AutoCloseable {

    public enum Problem { NONE, EMPTY, TOO_LONG }

    public static final int MAX_BYTES = 1024;

    private byte[] utf8;

    private KeyringPhrase(byte[] utf8) {
        this.utf8 = utf8;
    }

    public static Problem check(CharSequence typed) {
        byte[] formed = form(typed);
        Problem problem = problem(formed);
        Arrays.fill(formed, (byte) 0);
        return problem;
    }

    /** Null unless {@link #check} finds no problem. */
    public static KeyringPhrase of(CharSequence typed) {
        byte[] formed = form(typed);
        if (problem(formed) != Problem.NONE) {
            Arrays.fill(formed, (byte) 0);
            return null;
        }
        return new KeyringPhrase(formed);
    }

    /** Takes the array, which already holds a phrase in its form. */
    static KeyringPhrase fromBytes(byte[] utf8) {
        return new KeyringPhrase(utf8);
    }

    /** The array itself, not a copy. */
    byte[] bytes() {
        if (utf8 == null) {
            throw new IllegalStateException("closed");
        }
        return utf8;
    }

    public String toText() {
        return new String(bytes(), StandardCharsets.UTF_8);
    }

    /** Compares in constant time. */
    public boolean sameAs(KeyringPhrase other) {
        return MessageDigest.isEqual(bytes(), other.bytes());
    }

    @Override
    public void close() {
        if (utf8 != null) {
            Arrays.fill(utf8, (byte) 0);
            utf8 = null;
        }
    }

    private static Problem problem(byte[] formed) {
        if (formed.length == 0) {
            return Problem.EMPTY;
        }
        return formed.length > MAX_BYTES ? Problem.TOO_LONG : Problem.NONE;
    }

    /** White space cut from both ends, then NFC, as the Aether bot does before using a phrase. */
    private static byte[] form(CharSequence typed) {
        int start = 0;
        int end = typed.length();
        while (start < end && isWhiteSpace(typed.charAt(start))) {
            start++;
        }
        while (end > start && isWhiteSpace(typed.charAt(end - 1))) {
            end--;
        }
        CharSequence cut = CharBuffer.wrap(typed, start, end);
        // Normalizing makes a String, so don't when there is nothing to change
        if (!Normalizer.isNormalized(cut, Normalizer.Form.NFC)) {
            cut = Normalizer.normalize(cut, Normalizer.Form.NFC);
        }
        return encode(cut);
    }

    /** Encodes through a buffer of its own, which can be wiped. */
    private static byte[] encode(CharSequence text) {
        CharsetEncoder encoder = StandardCharsets.UTF_8.newEncoder()
                .onMalformedInput(CodingErrorAction.REPLACE);
        ByteBuffer buffer = ByteBuffer.allocate(text.length() * 3);
        encoder.encode(CharBuffer.wrap(text), buffer, true);
        encoder.flush(buffer);
        byte[] bytes = Arrays.copyOf(buffer.array(), buffer.position());
        Arrays.fill(buffer.array(), (byte) 0);
        return bytes;
    }

    /** The White_Space property of Unicode, which {@link Character#isWhitespace} doesn't follow. */
    private static boolean isWhiteSpace(char c) {
        return c >= 0x09 && c <= 0x0d || c == 0x20 || c == 0x85 || c == 0xa0 || c == 0x1680
                || c >= 0x2000 && c <= 0x200a || c == 0x2028 || c == 0x2029 || c == 0x202f
                || c == 0x205f || c == 0x3000;
    }
}
