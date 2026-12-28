package app.exteraless.privatechats;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.text.Normalizer;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Turns a secret phrase into a key, and a key into the check value that is stored instead of it. */
final class PhraseKey {

    static final int MIN_LENGTH = 4;
    /** Of the folders made before IDs. Their phrases are looked for in ordinary searches. */
    static final int OLD_MIN_LENGTH = 8;

    private static final String HMAC = "HmacSHA256";
    private static final String CHECK_CONTEXT = "mauve.private-chats.check.v1";

    private PhraseKey() {
    }

    /** Keyboards capitalize the first letter and add a space after the last word. */
    static String normalize(String text) {
        return Normalizer.normalize(trim(text).toLowerCase(Locale.ROOT), Normalizer.Form.NFC);
    }

    /** Unlike String.trim() it also drops no-break and other Unicode spaces. */
    static String trim(String text) {
        int start = 0;
        int end = text.length();
        while (start < end && isSpace(text.charAt(start))) {
            start++;
        }
        while (end > start && isSpace(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(start, end);
    }

    static boolean isLongEnough(String text) {
        return length(text) >= MIN_LENGTH;
    }

    static boolean canBeOldPhrase(String text) {
        return length(text) >= OLD_MIN_LENGTH;
    }

    private static int length(String text) {
        if (text == null) {
            return 0;
        }
        final String phrase = normalize(text);
        return phrase.codePointCount(0, phrase.length());
    }

    /** PBKDF2 by hand: the platform's PBKDF2WithHmacSHA256 needs API 26. */
    static byte[] derive(String phrase, byte[] salt, int iterations) {
        final Mac mac = hmac(normalize(phrase).getBytes(StandardCharsets.UTF_8));
        mac.update(salt);
        // The key is as long as the hash, so the first block is all of it
        byte[] block = mac.doFinal(new byte[]{0, 0, 0, 1});
        final byte[] key = block.clone();
        for (int i = 1; i < iterations; i++) {
            block = mac.doFinal(block);
            for (int j = 0; j < key.length; j++) {
                key[j] ^= block[j];
            }
        }
        return key;
    }

    static byte[] check(byte[] key) {
        return hmac(key).doFinal(CHECK_CONTEXT.getBytes(StandardCharsets.UTF_8));
    }

    private static Mac hmac(byte[] key) {
        try {
            final Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(key, HMAC));
            return mac;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean isSpace(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }
}
