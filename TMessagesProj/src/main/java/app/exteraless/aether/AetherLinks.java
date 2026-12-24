package app.exteraless.aether;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Which links of the server may be opened. */
final class AetherLinks {

    // As strict as this, no two parsers can read the same link differently
    private static final Pattern BOT_LINK = Pattern.compile("https://t\\.me/([A-Za-z0-9_]+)(?:\\?start=[A-Za-z0-9_-]+)?");

    private AetherLinks() {
    }

    /** @param bot without "@" */
    static boolean isAllowed(String link, String bot) {
        if (link == null) {
            return false;
        }
        Matcher matcher = BOT_LINK.matcher(link);
        return matcher.matches() && matcher.group(1).equalsIgnoreCase(bot);
    }
}
