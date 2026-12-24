package app.exteraless.aether;

import java.util.Locale;

/** What is written the same way in every language. */
public final class AetherFormat {

    private AetherFormat() {
    }

    public static String money(long cents) {
        long absolute = Math.abs(cents);
        return String.format(Locale.US, "%s$%,d.%02d", cents < 0 ? "-" : "", absolute / 100, absolute % 100);
    }

    /** A plan this version doesn't know has its own name with a capital letter. */
    public static String planName(String tier) {
        return tier.isEmpty() ? tier : tier.substring(0, 1).toUpperCase(Locale.ROOT) + tier.substring(1);
    }
}
