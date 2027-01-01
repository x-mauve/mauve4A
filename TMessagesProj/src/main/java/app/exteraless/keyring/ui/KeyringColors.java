package app.exteraless.keyring.ui;

/** The blends of the page, as plain colors. */
final class KeyringColors {

    private KeyringColors() {
    }

    /** What the accent buttons and cards lie on. */
    static int soft(int card, int accent) {
        return blend(card, accent, 0.12f);
    }

    /** The ring the keys hang on. */
    static int ring(int background, int accent) {
        return blend(background, accent, 0.30f);
    }

    static int secondKey(int card, int accent) {
        return blend(card, accent, 0.55f);
    }

    static int dashedKey(int card, int accent) {
        return blend(card, accent, 0.45f);
    }

    static int secondGrayKey(int card, int gray) {
        return blend(card, gray, 0.60f);
    }

    static int redSoft(int card, int red) {
        return blend(card, red, 0.10f);
    }

    /** @param share how much of the second color, from 0 to 1 */
    static int blend(int first, int second, float share) {
        int color = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int from = first >>> shift & 0xff;
            int to = second >>> shift & 0xff;
            color |= Math.round(from + (to - from) * share) << shift;
        }
        return color;
    }
}
