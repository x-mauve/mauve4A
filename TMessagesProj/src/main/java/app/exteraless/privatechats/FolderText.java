package app.exteraless.privatechats;

import java.text.Normalizer;

/** What counts as an ID or a name of a private folder, and when two IDs are the same. */
final class FolderText {

    static final int MIN_ID_LENGTH = 3;
    static final int MAX_LENGTH = 32;

    private FolderText() {
    }

    /** The text as it's stored and shown. */
    static String clean(String text) {
        return text == null ? "" : Normalizer.normalize(PhraseKey.trim(text), Normalizer.Form.NFC);
    }

    static boolean isId(String text) {
        final int length = length(text);
        return length >= MIN_ID_LENGTH && length <= MAX_LENGTH;
    }

    static boolean isName(String text) {
        return length(text) <= MAX_LENGTH;
    }

    static boolean same(String a, String b) {
        return a != null && b != null && PhraseKey.normalize(a).equals(PhraseKey.normalize(b));
    }

    private static int length(String text) {
        final String clean = clean(text);
        return clean.codePointCount(0, clean.length());
    }
}
